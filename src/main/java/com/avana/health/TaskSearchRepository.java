package main.java.com.avana.health;

import java.util.List;
import java.util.Optional;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TaskSearchRepository extends ElasticsearchRepository<TaskDocument, Long> {
    List<TaskDocument> findByUserId(Long userId);
    Optional<TaskDocument> findByIdAndUserId(Long id, Long userId);
    void deleteByUserId(Long userId);
}