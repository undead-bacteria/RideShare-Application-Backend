package com.rideshare_backend.repository;

import com.rideshare_backend.entity.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

  // used during login and jwt validation
  Optional<User> findByEmail(String email);

  // check for duplicate registration
  boolean existsByEmail(String email);

  boolean existsByPhone(String phone);
}
