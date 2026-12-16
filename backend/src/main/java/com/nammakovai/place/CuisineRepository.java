package com.nammakovai.place;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CuisineRepository extends JpaRepository<Cuisine, Long> {

    List<Cuisine> findAllByOrderByName();
}
