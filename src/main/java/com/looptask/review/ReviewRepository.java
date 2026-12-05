package com.looptask.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByProjectIdAndReviewerUserId(Long projectId, Long reviewerUserId);

    List<Review> findByProjectIdOrderByCreatedAtDesc(Long projectId);

    Page<Review> findByRevieweeUserIdOrderByCreatedAtDesc(Long revieweeUserId, Pageable pageable);

    long countByRevieweeUserId(Long revieweeUserId);

    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.revieweeUserId = :userId")
    Double findAverageRatingByRevieweeUserId(@Param("userId") Long userId);

    @Query("""
            SELECT r.revieweeUserId, AVG(r.rating), COUNT(r)
            FROM Review r
            WHERE r.revieweeUserId IN :userIds
            GROUP BY r.revieweeUserId
            """)
    List<Object[]> findRatingStatsByUserIds(@Param("userIds") Collection<Long> userIds);
}
