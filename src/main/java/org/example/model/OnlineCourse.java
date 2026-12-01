package org.example.model;


import jakarta.persistence.Entity;

@Entity
public class OnlineCourse extends Course{
    private String platform;
    private Integer maxStudents;


    public Integer getMaxStudents() {
        return maxStudents;
    }

    public void setMaxStudents(Integer maxStudents) {
        this.maxStudents = maxStudents;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    @Override
    public String toString() {
        return "OnlineCourse{" +
                "id=" + getId() +
                ", name='" + getName() + '\'' +
                ", platform='" + platform + '\'' +
                ", maxStudents=" + maxStudents +
                '}';
    }
}
