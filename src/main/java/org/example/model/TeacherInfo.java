package org.example.model;

import jakarta.persistence.Embeddable;

@Embeddable
public class TeacherInfo {

    private String city;
    private Integer experience;

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public Integer getExperience() {
        return experience;
    }

    public void setExperience(Integer experience) {
        this.experience = experience;
    }

    @Override
    public String toString() {
        return "TeacherInfo{" +
                "city='" + city + '\'' +
                ", experience=" + experience +
                '}';
    }
}
