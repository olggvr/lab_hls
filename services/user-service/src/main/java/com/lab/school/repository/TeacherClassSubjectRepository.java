package com.lab.school.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.lab.school.entity.TeacherClassSubject;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TeacherClassSubjectRepository extends JpaRepository<TeacherClassSubject, Long> {

    @EntityGraph(attributePaths = {"schoolClass", "subject"})
    List<TeacherClassSubject> findByTeacherId(Long teacherId);

    Optional<TeacherClassSubject> findByIdAndTeacherId(Long id, Long teacherId);

    boolean existsByTeacherIdAndSchoolClassIdAndSubjectIdAndAcademicYear(
            Long teacherId, Long classId, Long subjectId, String academicYear);

    boolean existsByTeacherIdAndSchoolClassIdAndSubjectId(Long teacherId, Long classId, Long subjectId);

    /** Ведёт ли учитель (по users.id) хоть один предмет в классе. */
    boolean existsByTeacher_User_IdAndSchoolClass_Id(Long teacherUserId, Long classId);

    @Query("select distinct w.schoolClass.id from TeacherClassSubject w where w.teacher.user.id = :userId")
    List<Long> findClassIdsByTeacherUserId(@Param("userId") Long teacherUserId);
}
