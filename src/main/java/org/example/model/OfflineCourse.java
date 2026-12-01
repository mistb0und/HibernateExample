package org.example.model;

import jakarta.persistence.Entity;

@Entity
public class OfflineCourse extends  Course {
    private String classroom;
    private Integer seats;

    public String getClassroom() {
        return classroom;
    }

    public void setClassroom(String classroom) {
        this.classroom = classroom;
    }

    public Integer getSeats() {
        return seats;
    }

    public void setSeats(Integer seats) {
        this.seats = seats;
    }

    @Override
    public String toString() {
        return "OfflineCourse{" +
                "id=" + getId() +
                ", name='" + getName() + '\'' +
                ", classroom='" + classroom + '\'' +
                ", seats=" + seats +
                '}';
    }
}
