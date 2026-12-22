package com.flowsight.dto.account;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.ToString;

@Data
public class DeleteAccountRequest {

    @NotBlank(message = "Enter your password to delete the account")
    @ToString.Exclude
    private String password;
}
