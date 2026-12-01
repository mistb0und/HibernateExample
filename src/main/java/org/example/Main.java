package org.example;

import jakarta.persistence.*;
import jakarta.persistence.criteria.*;
import org.example.model.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

class Main {
    static void main(String[] args) {
        EntityManagerFactory emf = Persistence.createEntityManagerFactory("skillbox");
        EntityManager em = emf.createEntityManager();
        demoStudentRegistration(em);
        em.close();
        emf.close();
    }

    private static void demoStudentRegistration(EntityManager em) {
        // Створюємо студента без registrationDate
        inTransaction(em, entityManager -> {
            Student student = new Student();
            student.setName("John" + System.currentTimeMillis());
            student.setAge(20);
            //registrationDate не ставимо - @PrePersist має виставити
            entityManager.persist(student);
            System.out.println("registrationDate: " + student.getRegistrationDate());
        });

        // Створюємо студента з явною датою - @PrePersist не має перезаписати
        inTransaction(em, entityManager -> {
            Student student = new Student();
            student.setName("Mike" + System.currentTimeMillis());
            student.setAge(30);
            student.setRegistrationDate(LocalDateTime.of(2000, Month.JANUARY, 1, 0, 0, 0));
            entityManager.persist(student);
            System.out.println("explicit date: " + student.getRegistrationDate());
        });
    }

    private static void demoLifecycle(EntityManager em) {
        // Створюємо - @PrePersist має виставити createdAt/updatedAt
        inTransaction(em, entityManager -> {
            Course course = new Course();
            course.setName("LifeCycle Course" + System.currentTimeMillis());
            course.setType(CourseType.BUSINESS);
            entityManager.persist(course);
            System.out.println("createdAt: " + course.getCreatedAt()); //вже заповнений
        });
        // Оновлюємо - @PrePersist має змінити updateAt
        inTransaction(em, entityManager -> {
            Course course = entityManager.createQuery(
                    "select c from Course c where c.name like 'LifeCycle Course%'", Course.class
            ).setMaxResults(1).getSingleResult();
            System.out.println("before update: " + course.getUpdatedAt());
            course.setDescription("updated");
            // commit -> @PreUpdate
        });
        // Перевіряємо
        inTransaction(em, entityManager -> {
            Course course = entityManager.createQuery(
                    "select c from Course c where c.name like 'LifeCycle Course%'", Course.class
            ).setMaxResults(1).getSingleResult();
            System.out.println("after update: " + course.getUpdatedAt());
            System.out.println("createdAt update: " + course.getCreatedAt());
        });
    }

    private static void demoGetReference(EntityManager em) {
        inTransaction(em, entityManager -> {
            Course proxy  = entityManager.getReference(Course.class, 1);
            System.out.println("class: " + proxy.getClass()); //HibernateProxy / ByteBuddy
            System.out.println("id: " + proxy.getId()); // id відомий - без SELECT

            // При зверненні до поля, буде SELECT
            System.out.println("name: " + proxy.getName());

            //Hibernate зробить DELETE по id, не читаючи рядок
            //Якщо рядка немає, то може викинути EntityNotFoundException
            entityManager.remove(entityManager.getReference(Course.class, 1));
        });
    }

    private static void demoFlush(EntityManager em) {
        inTransaction(em, entityManager -> {
            Course course = entityManager.find(Course.class, 1); // managed
            course.setName("Before flush " + System.currentTimeMillis());
            System.out.println("--- Після setName - UPDATE ще не в логах ---");

            entityManager.flush();
            System.out.println("--- Після flush - UPDATE вже є ---");


            course.setDescription("change after flush"); // ще один UPDATE при commit
        });
    }


    private static void demoConvert(EntityManager em) {
        String name = "Price Course " + System.currentTimeMillis();

        //Створення курса
        inTransaction(em, entityManager -> {
            Course course = new Course();
            course.setName(name);
            course.setType(CourseType.BUSINESS);
            course.setPrice(new BigDecimal("19.99"));
            entityManager.persist(course);
        });

        //Читаємо назад - перевіряємо конвертер
        inTransaction(em, entityManager -> {
            Course course = entityManager.createQuery("select c from Course c where c.name = :name", Course.class)
                    .setParameter("name", name)
                    .getSingleResult();
            System.out.println(course.getName() + " Price = " + course.getPrice());
            System.out.println("Type: " + course.getPrice().getClass());
        });

        //Дивимось сиру БД - має бути 1999(копійки)
        inTransaction(em, entityManager -> {
            Object dbPrice = entityManager.createNativeQuery(
                            "select c.price from Courses c where c.name = ?"
                    )
                    .setParameter(1, name)
                    .getSingleResult();
            System.out.println("DB price: " + dbPrice);
        });
    }

    private static void demoSoftDelete(EntityManager em) {
        String name = "SoftDelete Course " + System.currentTimeMillis();
        // 1. Створюємо курс
        inTransaction(em, entityManager -> {
            Course course = new Course();
            course.setName(name);
            course.setType(CourseType.BUSINESS);
            entityManager.persist(course);
        });

        // 2. "Видаляємо" — ставимо deleted = true (фізично рядок лишається)
        inTransaction(em, entityManager -> {
            Course course = entityManager.createQuery(
                            "select c from Course c where c.name = :name", Course.class)
                    .setParameter("name", name)
                    .getSingleResult();
//            course.setDeleted(true);
            entityManager.remove(course);
        });

        // 3. Перевірка: JPQL не бачить, native SQL бачить
        inTransaction(em, entityManager -> {
            long visible = entityManager.createQuery(
                            "select count(c) from Course c where c.name = :name", Long.class)
                    .setParameter("name", name)
                    .getSingleResult();
            System.out.println("JPQL visible: " + visible); // 0 — @SQLRestriction відфільтрував

            Object inDb = entityManager.createNativeQuery(
                            "select count(*) from Courses where name = ?")
                    .setParameter(1, name)
                    .getSingleResult();
            System.out.println("Native SQL count: " + inDb); // 1 — рядок фізично є
        });
    }

    private static void demoCascadeDelete(EntityManager em) {
        // 1. Створюємо вчителя з 2 курсами і persist ТІЛЬКИ вчителя
        inTransaction(em, entityManager -> {
            Teacher teacher = new Teacher();
            teacher.setName("Cascade Teacher");
            teacher.setSalary(BigDecimal.valueOf(100));
            teacher.setAge(30);

            Course course = new Course();
            course.setName("Cascade Course 1");
            course.setType(CourseType.PROGRAMMING);
            course.setTeacher(teacher);
            teacher.getCourses().add(course); // bidirectional sync — інакше cascade нічого не зробить

            Course secondCourse = new Course();
            secondCourse.setName("Cascade Course 2");
            secondCourse.setType(CourseType.DESIGN);
            secondCourse.setTeacher(teacher);
            teacher.getCourses().add(secondCourse);

            entityManager.persist(teacher); // cascade ALL -> обидва курси INSERTнуться
        });

        // Перевірка після persist: cascade ALL має був INSERTнути обидва курси
        inTransaction(em, entityManager -> {
            long saved = entityManager.createQuery(
                    "select count(c) from Course c where c.name like 'Cascade Course%'", Long.class
            ).getSingleResult();
            System.out.println("Cascade courses after persist: " + saved); // має бути 2
        });

        // 2. Видаляємо вчителя -> cascade REMOVE видалить і курси
        inTransaction(em, entityManager -> {
            Teacher teacher = entityManager.createQuery(
                    "select t from Teacher t where t.name = 'Cascade Teacher'", Teacher.class
            ).getSingleResult();
            entityManager.remove(teacher);
        });

        // 3. Перевірка: курсів не лишилось в БД
        em.clear();
        inTransaction(em, entityManager -> {
            long count = entityManager.createQuery(
                    "select count(c) from Course c where c.name like 'Cascade Course%'", Long.class
            ).getSingleResult();
            System.out.println(count);
        });
    }

    private static void demoOptimisticLock(EntityManagerFactory emf) {
        EntityManager em1 = emf.createEntityManager();
        EntityManager em2 = emf.createEntityManager();

        Course course1 = em1.find(Course.class, 1);
        Course course2 = em2.find(Course.class, 1);

        // Унікальні значення, щоб обидва UPDATE гарантовано відбулись (інакше dirty checking пропустить "пустий" коміт)
        course1.setName("name from em1 " + System.currentTimeMillis());
        course2.setName("name from em2 " + System.currentTimeMillis());

        // Транзакція 1 — пройде успішно
        em1.getTransaction().begin();
        em1.getTransaction().commit();
        System.out.println("em1 committed, version = " + course1.getVersion());

        // Транзакція 2 — впаде з OptimisticLockException
        try {
            em2.getTransaction().begin();
            em2.getTransaction().commit();
            System.out.println("em2 committed");
        } catch (RollbackException e) {
            Throwable cause = e.getCause();
            System.out.println("em2 failed: " + cause.getClass().getSimpleName());
            System.out.println("message: " + cause.getMessage());
        }

        // Перевірка: в БД лишилось ім'я від em1
        // clear() потрібен, бо find інакше поверне об'єкт з кешу persistence context
        em1.clear();
        Course fresh = em1.find(Course.class, 1);
        System.out.println("DB name: " + fresh.getName() + ", version = " + fresh.getVersion());

        em1.close();
        em2.close();
    }

    private static void demoInheritance(EntityManager em) {
        inTransaction(em, entityManager -> {
            OnlineCourse onlineCourse = new OnlineCourse();
            OfflineCourse offlineCourse = new OfflineCourse();
            onlineCourse.setName("Java Online");
            onlineCourse.setType(CourseType.PROGRAMMING);
            onlineCourse.setMaxStudents(123);
            onlineCourse.setPlatform("first");
            offlineCourse.setName("Java Offline");
            offlineCourse.setType(CourseType.PROGRAMMING);
            offlineCourse.setClassroom("second");
            offlineCourse.setSeats(124);

            entityManager.persist(onlineCourse);
            entityManager.persist(offlineCourse);


            List<Course> all = entityManager.createQuery(
                    "select c from Course c", Course.class).getResultList();
            all.forEach(c -> System.out.println(c.getClass().getSimpleName() + " | " + c.getName()));

            List<OnlineCourse> online = entityManager.createQuery(
                    "select c from OnlineCourse c", OnlineCourse.class).getResultList();
            online.forEach(System.out::println);

            List<OfflineCourse> offline = entityManager.createQuery(
                    "select c from OfflineCourse c", OfflineCourse.class).getResultList();
            offline.forEach(System.out::println);

        });
    }

    private static void checkBatchSize(EntityManager em) {
        inTransaction(em, entityManager -> {
            List<Course> courses = entityManager.createQuery("select c from Course c", Course.class).getResultList();
            for (Course c : courses) {
                c.getStudents().size(); // N+1: 1 запит курсів + N запитів студентів (BatchSize=10 - 1 запит по 10 курсів)
            }
        });
    }

    private static void versionCheck(EntityManager em) {
        inTransaction(em, entityManager -> {
            Course course = entityManager.find(Course.class, 1);
            System.out.println("Version before " + course.getVersion());
            course.setPrice(new BigDecimal("9999.99"));
        });

        em.clear();

        inTransaction(em, entityManager -> {
            Course course = entityManager.find(Course.class, 1);
            System.out.println("Version before " + course.getVersion());
            course.setPrice(new BigDecimal("8888.88"));
        });
    }

    private static void paginationCheck(EntityManager em) {
        inTransaction(em, entityManager -> {
            List<Course> page1 = entityManager.createQuery(
                    "select c from Course c order by c.id", Course.class
            ).setFirstResult(0).setMaxResults(5).getResultList();
            page1.forEach(c -> System.out.println(c.getId() + " " + c.getName()));

            List<Course> page2 = entityManager.createQuery(
                    "select c from Course c order by c.id", Course.class
            ).setFirstResult(5).setMaxResults(5).getResultList();
            page2.forEach(c -> System.out.println(c.getId() + " " + c.getName()));

            long total = entityManager.createQuery("select count(c) from Course c", Long.class).getSingleResult();

            int pages = (int) Math.ceil((double) total / 5);

            System.out.println("Total: " + total);
            System.out.println("Pages: " + pages);
        });
    }

    private static void tupleCheck(EntityManager em) {
        inTransaction(em, entityManager -> {
            CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
            CriteriaQuery<Tuple> query = criteriaBuilder.createQuery(Tuple.class);

            Root<Course> courseRoot = query.from(Course.class);
            Join<Course, Teacher> teacherJoin = courseRoot.join("teacher", JoinType.LEFT);
            Join<Course, Student> studentJoin = courseRoot.join("students", JoinType.LEFT);


            query.select(criteriaBuilder.tuple(courseRoot.alias("course"), teacherJoin.alias("teacher"), studentJoin.alias("student")));

            List<Tuple> resultList = entityManager.createQuery(query).getResultList();

            for (Tuple t : resultList) {
                Course course = t.get("course", Course.class);
                Teacher teacher = t.get("teacher", Teacher.class);
                Student student = t.get("student", Student.class);
                System.out.println(course.getName() + " | " + (teacher != null ? teacher.getName() : "no teacher") + " | " + (student != null ? student.getName() : "no students"));
            }
        });
    }


    private static void getTeacherAge(EntityManager em, int age) {
        CriteriaBuilder criteriaBuilder = em.getCriteriaBuilder();
        CriteriaQuery<Course> query = criteriaBuilder.createQuery(Course.class);
        Root<Course> from = query.from(Course.class);
        from.<Course, Teacher>fetch("teacher", JoinType.LEFT);
        Join<Course, Teacher> join = from.<Course, Teacher>join("teacher", JoinType.LEFT);

        query.where(criteriaBuilder.gt(join.get("age"), age));
        query.select(from);

        List<Course> resultList = em.createQuery(query).getResultList();
        resultList.forEach(System.out::println);
    }

    private static void entityGraphCheck(EntityManager em) {
        inTransaction(em, entityManager -> {
            EntityGraph<Course> entityGraph = entityManager.createEntityGraph(Course.class);

            List<Course> resultList = entityManager.createQuery("select c from Course c", Course.class).setHint("jakarta.persistence.fetchgraph", "Course.full").getResultList();

            resultList.forEach(System.out::println);

        });
    }

    private static void orphanCheck(EntityManager em) {
        inTransaction(em, entityManager -> {
            Teacher teacher = entityManager.createQuery("select t from Teacher t join t.courses", Teacher.class).setMaxResults(1).getSingleResult();
            Course removed = teacher.getCourses().getFirst();
            System.out.println("Removing: " + removed.getName());
            teacher.getCourses().remove(removed);
        });

        em.clear();
        Teacher teacher = em.createQuery("select t from Teacher t join t.courses", Teacher.class).setMaxResults(1).getSingleResult();
        System.out.println("Courses left: " + teacher.getCourses().size());
    }

    private static void testCascade(EntityManager em) {
        Course course = new Course();
        course.setName("Course");
        course.setType(CourseType.BUSINESS);
        course.setDuration(110);
        course.setDescription("desc");
        course.setPrice(BigDecimal.valueOf(7717));

        Teacher teacher = new Teacher();
        teacher.setName("New Teacher");
        teacher.setSalary(BigDecimal.valueOf(100));
        teacher.setAge(30);
        course.setTeacher(teacher);

        inTransaction(em, (Consumer<EntityManager>) em2 -> em2.persist(course)); // що станеться?
    }

    private static void nPlusOneCheck(EntityManager em) {
        inTransaction(em, entityManager -> {
            List<Course> courses = entityManager.createQuery("select c from Course c join fetch c.students", Course.class).getResultList();

            for (Course course : courses) {
                System.out.println(course.getName() + " students: " + course.getStudents().size());
            }
        });
    }

    private static void mergeCheck(EntityManager em) {
        Course detachedCourse = new Course();
        detachedCourse.setName("Merged Course");
        detachedCourse.setType(CourseType.BUSINESS);
        detachedCourse.setDuration(10);
        detachedCourse.setDescription("desc");
        detachedCourse.setId(getCourse(em, 1).getId());
        detachedCourse.setPrice(BigDecimal.valueOf(777));

        inTransaction(em, entityManager -> {
            Course managed = entityManager.merge(detachedCourse);
            System.out.println("detached contains: " + entityManager.contains(detachedCourse));
            System.out.println("managed contains: " + entityManager.contains(managed));
            System.out.println("same object: " + (managed == detachedCourse));
            System.out.println("managed name: " + managed.getName());
        });

        // Перевірка в БД: clear() спорожняє кеш, find піде в БД
        em.clear();
        Course fromDb = getCourse(em, detachedCourse.getId());
        System.out.println("DB name: " + fromDb.getName());
        System.out.println("DB price: " + fromDb.getPrice());
    }

    private static void checkConditions(EntityManager em) {
        inTransaction(em, entityManager -> {
            Course course = new Course();
            course.setName("Test");
            course.setType(CourseType.BUSINESS);  // NOT NULL
            course.setPrice(BigDecimal.valueOf(1000));                 // якщо NOT NULL
            course.setDuration(10);
            course.setDescription("desc");
            // transient: Hibernate про нього не знає
            System.out.println("new: " + entityManager.contains(course)); // false

            entityManager.persist(course);
            // managed: під наглядом
            System.out.println("after persist: " + entityManager.contains(course)); // true

            entityManager.flush(); // щоб ID згенерувався
            System.out.println("id: " + course.getId());

            entityManager.clear();
            // detached: вийшов з persistence context
            System.out.println("after clear: " + entityManager.contains(course)); // false

            Course found = entityManager.find(Course.class, course.getId());
            // managed знову — і це ІНШИЙ об'єкт, ніж course!
            System.out.println("found == course: " + (found == course)); // false
            System.out.println("after find: " + entityManager.contains(found)); // true
        });
    }

    private static void clearCheck(EntityManager em) {
        inTransaction(em, entityManager -> {
            Course course = getCourse(entityManager, 1);
            course.setPrice(BigDecimal.valueOf(40_000));
            entityManager.clear();
        });
    }

    private static void dirtyChecking(EntityManager em) {
        // Dirty checking: find повертає managed-сутність,
        // зміна поля + commit -> Hibernate сам генерує UPDATE
        inTransaction(em, entityManager -> {
            Course course = getCourse(entityManager, 1);
            System.out.println("Before: " + course.getName() + " price=" + course.getPrice());
            course.setPrice(BigDecimal.valueOf(30000));
            // жодного update-методу не викликаємо
        });

        // em.clear() спорожняє persistence context — наступний find
        // піде в БД, а не поверне той самий об'єкт з кешу
        em.clear();
        Course reloaded = getCourse(em, 1);
        System.out.println("After: " + reloaded.getName() + " price=" + reloaded.getPrice());
    }

    private static List<Course> getCourseGreaterThanPrice(EntityManager em, int price) {
        return inTransaction(em, entityManager -> {
            CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
            CriteriaQuery<Course> query = criteriaBuilder.createQuery(Course.class);
            Root<Course> from = query.from(Course.class);
            query.select(from).where(criteriaBuilder.greaterThan(from.<Integer>get("price"), price));
            return entityManager.createQuery(query).getResultList();
        });
    }

    private static List<Course> getListCourse(EntityManager em) {
        return inTransaction(em, entityManager -> {
            CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
            CriteriaQuery<Course> query = criteriaBuilder.createQuery(Course.class);
            Root<Course> from = query.from(Course.class);
            query.select(from);
            return entityManager.createQuery(query).getResultList();
        });
    }

    private static List<Student> printStudents(EntityManager em) {
        return inTransaction(em, entityManager -> {
            return entityManager.createQuery("select c from Course c", Course.class).getResultList().stream().map(Course::getStudents).filter(Objects::nonNull).flatMap(List::stream).distinct().toList();
        });
    }

    private static void printTeacherName(EntityManager em, String name) {
        inTransaction(em, entityManager -> {
            entityManager.createQuery(
                            "select c from Course c where c.name=:name", Course.class
                    )
                    .setParameter("name", name).
                    getResultList()
                    .stream()
                    .map(Course::getTeacher).
                    findFirst()
                    .ifPresent(teacher -> System.out.println(teacher.getName()));
        });
    }

    private static void deleteCourse(EntityManager em, int id) {
        inTransaction(em, entityManager -> {
            Course course = entityManager.find(Course.class, id);
            if (course != null) {
                entityManager.remove(course);
            }
        });
    }

    private static void deleteCourseByName(EntityManager em, String name) {
        inTransaction(em, entityManager -> {
            entityManager.createQuery("SELECT c FROM Course c WHERE c.name = :name", Course.class).setParameter("name", name).getResultList().stream().findFirst().ifPresent(entityManager::remove);
        });
    }

    private static void setNameCourse(EntityManager em, int id, String name) {
        inTransaction(em, entityManager -> {
            Course course = entityManager.find(Course.class, id);
            if (course != null) {
                course.setName(name);
            }
        });
    }

    private static void saveCourse(EntityManager em) {
        Course course = new Course();
        course.setName("Course 1");
        course.setDescription("Course 1");
        course.setType(CourseType.BUSINESS);
        inTransaction(em, (Consumer<EntityManager>) entityManager -> entityManager.persist(course));

        System.out.println("Saved course with id: " + course.getId());
    }

    private static <T> T inTransaction(EntityManager em, Function<EntityManager, T> action) {
        EntityTransaction transaction = em.getTransaction();
        transaction.begin();
        try {
            T result = action.apply(em);
            transaction.commit();
            return result;
        } catch (RuntimeException e) {
            transaction.rollback();
            throw e;
        }
    }

    private static void inTransaction(EntityManager em, Consumer<EntityManager> action) {
        inTransaction(em, entityManager -> {
            action.accept(entityManager);
            return null;
        });
    }

    private static Course getCourse(EntityManager em, int id) {
        return em.find(Course.class, id);
    }
}
