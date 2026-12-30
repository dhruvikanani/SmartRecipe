package com.example.smartrecipe.models;

import com.google.gson.annotations.SerializedName;

public class AuthResponse {
    @SerializedName("success")
    private boolean success;

    @SerializedName("message")
    private String message;

    @SerializedName("token")
    private String token;

    @SerializedName("user")
    private User user;

    @SerializedName("requires2FA")
    private boolean requires2FA;

    @SerializedName("email")
    private String email;

    public boolean isSuccess() { return success; }
    public String getMessage() { return message; }
    public String getToken() { return token; }
    public User getUser() { return user; }
    public boolean isRequires2FA() { return requires2FA; }
    public String getEmail() { return email; }
}
