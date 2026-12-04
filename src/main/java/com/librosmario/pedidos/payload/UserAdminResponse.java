package com.librosmario.pedidos.payload;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public class UserAdminResponse {
    private Long id;
    private String name;
    private String username;
    private String email;
    private List<String> roles;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    public UserAdminResponse() {
    }

    public UserAdminResponse(Long id, String name, String username, String email, List<String> roles) {
        this.id = id;
        this.name = name;
        this.username = username;
        this.email = email;
        this.roles = roles;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public List<String> getRoles() {
        return roles;
    }

    public void setRoles(List<String> roles) {
        this.roles = roles;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
