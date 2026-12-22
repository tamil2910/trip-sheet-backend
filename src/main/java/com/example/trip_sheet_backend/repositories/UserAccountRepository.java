package com.example.trip_sheet_backend.repositories;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.UserAccount;

public interface UserAccountRepository extends BaseRepository<UserAccount, UUID> {
  @Override
  @EntityGraph(attributePaths = {"role", "tenant", "roleGroups", "roleGroups.permissions"})
  Optional<UserAccount> findById(UUID id);

  @EntityGraph(attributePaths = {"role", "tenant", "roleGroups", "roleGroups.permissions"})
  Optional<UserAccount> findByEmail(String email);

  @EntityGraph(attributePaths = {"role", "tenant", "roleGroups", "roleGroups.permissions"})
  List<UserAccount> findTop2ByEmailIgnoreCase(String email);

  default Optional<UserAccount> findLoginEmail(String email) {
    return findByEmail(email).or(() -> {
      // Never choose between accounts that differ only in case.
      List<UserAccount> candidates = findTop2ByEmailIgnoreCase(email);
      return candidates.size() == 1 ? Optional.of(candidates.getFirst()) : Optional.empty();
    });
  }
  List<UserAccount> findAllByEmailOrderByCreatedAtDesc(String email);
  @EntityGraph(attributePaths = {"role", "tenant", "roleGroups", "roleGroups.permissions"})
  Optional<UserAccount> findByPhone(String phone);
  @EntityGraph(attributePaths = {"role", "tenant", "roleGroups", "roleGroups.permissions"})
  Optional<UserAccount> findByUsername(String username);

  boolean existsByEmail(String email);
  boolean existsByPhone(String phone);

}
