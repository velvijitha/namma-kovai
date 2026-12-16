package com.nammakovai.user;

import java.util.Collection;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Set<Role> findByNameIn(Collection<RoleName> names);
}
