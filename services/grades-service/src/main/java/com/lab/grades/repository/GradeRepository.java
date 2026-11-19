package com.lab.grades.repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.lab.grades.domain.GradeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GradeRepository extends JpaRepository<GradeEntity, Long> {
    Optional<GradeEntity> findBySubmissionId(Long submissionId);
    List<GradeEntity> findByStudentIdInOrderByGradedAtDesc(Collection<Long> studentIds);
    List<GradeEntity> findByTeacherIdOrderByGradedAtDesc(Long teacherId);
    List<GradeEntity> findByStudentIdInAndTeacherIdOrderByGradedAtDesc(Collection<Long> studentIds, Long teacherId);

    /** Синхронизация денормализованного ФИО ученика по событию из Kafka. */
    @Modifying
    @Query("update GradeEntity g set g.studentName = :name where g.studentId = :studentId and g.studentName <> :name")
    int renameStudent(@Param("studentId") Long studentId, @Param("name") String name);
}
