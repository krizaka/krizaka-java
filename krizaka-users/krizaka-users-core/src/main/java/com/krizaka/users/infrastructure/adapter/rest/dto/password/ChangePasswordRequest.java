package com.krizaka.users.infrastructure.adapter.rest.dto.password;

import com.krizaka.users.domain.exception.InvalidRequestException;

/** The password the person has, and the one they want. */
public record ChangePasswordRequest(String currentPassword, String newPassword) {
  /** Compact constructor validating required fields. */
  public ChangePasswordRequest {
    if (currentPassword == null || currentPassword.isBlank()) {
      throw new InvalidRequestException("Current password is required");
    }
    if (newPassword == null || newPassword.isBlank()) {
      throw new InvalidRequestException("New password is required");
    }
  }

  /** Never the passwords: a request is printed by a debug log. */
  @Override
  public String toString() {
    return "ChangePasswordRequest[hidden]";
  }
}
