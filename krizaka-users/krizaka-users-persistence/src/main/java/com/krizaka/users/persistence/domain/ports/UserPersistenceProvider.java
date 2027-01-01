package com.krizaka.users.persistence.domain.ports;

import com.krizaka.users.persistence.domain.model.UserDto;
import java.time.Instant;
import java.util.Optional;

/** Port interface for managing User persistence operations. */
public interface UserPersistenceProvider {

  Optional<UserDto> findById(String id);

  Optional<UserDto> findByEmailAndEnabledTrue(String email);

  Optional<UserDto> findByProviderAndProviderId(String provider, String providerId);

  long countByEmail(String email);

  /** Whether a user already has this username (usernames are unique). */
  boolean existsByUsername(String username);

  UserDto save(UserDto userDto);

  /** Changes the username and nothing else, whatever another transaction writes on the account. */
  void rename(String id, String username);

  UserDto create(UserDto userDto, String passwordHash);

  void deleteById(String id);

  /**
   * Updates the password hash and password_changed_at for a user identified by email.
   *
   * @param email The user's email address.
   * @param passwordHash The new BCrypt password hash.
   */
  void updatePasswordHashByEmail(String email, String passwordHash);

  /** Replaces the password if its hash is still the one given; {@code false} otherwise. */
  boolean replacePassword(String id, String checkedHash, String newHash);

  Optional<Instant> passwordChangedAt(String id);

  /** Stores a stronger hash of the same password; {@code password_changed_at} is not touched. */
  void rehashPasswordByEmail(String email, String passwordHash);

  /**
   * Resolves any user by email, regardless of enabled status.
   *
   * @param email The user's email address.
   * @return An Optional containing the matching UserDto, if found.
   */
  Optional<UserDto> findByEmail(String email);
}
