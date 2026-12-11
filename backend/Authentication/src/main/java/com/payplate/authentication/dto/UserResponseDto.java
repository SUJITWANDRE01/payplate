package com.payplate.authentication.dto;

import com.payplate.authentication.Entity.Question;
import com.payplate.authentication.Entity.Role;
import com.payplate.authentication.Entity.User;

public class UserResponseDto {

    private Integer userid;
    private String username;
    private String mobileno;
    private String address;
    private Role role;
    private Question question;

    public static UserResponseDto from(User user) {
        UserResponseDto dto = new UserResponseDto();
        dto.setUserid(user.getUserid());
        dto.setUsername(user.getUsername());
        dto.setMobileno(user.getMobileno());
        dto.setAddress(user.getAddress());
        dto.setRole(user.getRole());
        dto.setQuestion(user.getQuestion());
        return dto;
    }

    public Integer getUserid() {
        return userid;
    }

    public void setUserid(Integer userid) {
        this.userid = userid;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getMobileno() {
        return mobileno;
    }

    public void setMobileno(String mobileno) {
        this.mobileno = mobileno;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Question getQuestion() {
        return question;
    }

    public void setQuestion(Question question) {
        this.question = question;
    }
}
