package com.foodapp.price_reader.adapters.api.dto;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Data
public class LoginRequest {
    @NotBlank @Size(max = 100)
    private String username;
    @NotBlank @Size(max = 200)
    private String password;
}