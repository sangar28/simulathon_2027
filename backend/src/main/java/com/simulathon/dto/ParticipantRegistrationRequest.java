package com.simulathon.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ParticipantRegistrationRequest(
    @NotBlank(message = "Full name is required")
    @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters")
    String fullName,

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    String email,

    @NotBlank(message = "Phone number is required")
    @Pattern(
        regexp = "^\\+?[0-9\\s-]{10,20}$",
        message = "Phone number must contain 10 to 15 digits (optional leading +)"
    )
    String phone,

    @NotBlank(message = "Department is required")
    @Size(min = 2, max = 120, message = "Department must be between 2 and 120 characters")
    String department,

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
    @MaxUtf8Bytes(value = 72, message = "Password must not exceed 72 UTF-8 bytes")
    String password
) {
    public ParticipantRegistrationRequest {
        fullName = fullName != null ? fullName.trim() : null;
        email = email != null ? email.trim() : null;
        phone = phone != null ? phone.trim() : null;
        department = department != null ? department.trim() : null;
    }

    @Override
    public String toString() {
        return "ParticipantRegistrationRequest["
            + "fullName=" + fullName
            + ", email=" + email
            + ", phone=" + phone
            + ", department=" + department
            + ", password=[PROTECTED]"
            + ']';
    }
}
