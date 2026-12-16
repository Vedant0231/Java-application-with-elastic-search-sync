package main.java.com.avana.health;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {
    List<Task> findByUserId(Long userId);
    Optional<Task> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("UPDATE Task t SET t.isDeleted = true, t.updatedAt = CURRENT_TIMESTAMP WHERE t.user.id = :userId AND t.isDeleted = false")
    int softDeleteAllByUserId(@Param("userId") Long userId);
}