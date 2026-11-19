package com.lab.school.security;

import com.lab.common.security.AuthenticatedUser;
import com.lab.common.security.CurrentUser;
import com.lab.common.security.Roles;
import com.lab.school.entity.Parent;
import com.lab.school.repository.ParentRepository;
import com.lab.school.repository.ParentStudentRepository;
import com.lab.school.repository.StudentRepository;
import com.lab.school.repository.TeacherClassSubjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Динамические правила доступа, зависящие от текущего пользователя. Используются в
 * {@code @PreAuthorize("@access.xxx(#id)")} на контроллерах.
 * <ul>
 *     <li>SUPERVISOR — полный доступ;</li>
 *     <li>TEACHER — только ученики классов, где он ведёт предмет, и их родители;</li>
 *     <li>STUDENT — только свои данные;</li>
 *     <li>PARENT — только свои данные и данные своих детей.</li>
 * </ul>
 * Если объекта нет, правило возвращает false только для чужих данных: SUPERVISOR получит 404 из сервиса.
 */
@Component("access")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccessPolicy {

    private final StudentRepository studentRepository;
    private final ParentRepository parentRepository;
    private final ParentStudentRepository parentStudentRepository;
    private final TeacherClassSubjectRepository workloadRepository;

    public boolean isSelf(Long userId) {
        return userId != null && userId.equals(CurrentUser.get().id());
    }

    /** Карточка пользователя: администратор или сам пользователь. */
    public boolean canViewUser(Long userId) {
        AuthenticatedUser me = CurrentUser.get();
        return me.isSupervisor() || userId.equals(me.id());
    }

    /** Ученик: администратор, сам ученик, его родитель, учитель его класса. */
    public boolean canViewStudent(Long studentId) {
        AuthenticatedUser me = CurrentUser.get();
        if (me.isSupervisor()) {
            return true;
        }
        if (me.hasRole(Roles.STUDENT) && studentRepository.existsByIdAndUser_Id(studentId, me.id())) {
            return true;
        }
        if (me.hasRole(Roles.PARENT) && parentStudentRepository.existsByParent_User_IdAndStudent_Id(me.id(), studentId)) {
            return true;
        }
        return me.hasRole(Roles.TEACHER) && teachesStudent(me.id(), studentId);
    }

    /** Контакты родителей ученика: администратор, учитель класса ученика, родитель этого ученика. */
    public boolean canViewParentsOfStudent(Long studentId) {
        AuthenticatedUser me = CurrentUser.get();
        if (me.isSupervisor()) {
            return true;
        }
        if (me.hasRole(Roles.TEACHER) && teachesStudent(me.id(), studentId)) {
            return true;
        }
        return me.hasRole(Roles.PARENT) && parentStudentRepository.existsByParent_User_IdAndStudent_Id(me.id(), studentId);
    }

    /** Профиль родителя: администратор, сам родитель, учитель любого из его детей. */
    public boolean canViewParent(Long parentId) {
        AuthenticatedUser me = CurrentUser.get();
        if (me.isSupervisor()) {
            return true;
        }
        if (me.hasRole(Roles.PARENT) && isParentProfileOf(parentId, me.id())) {
            return true;
        }
        return me.hasRole(Roles.TEACHER) && parentStudentRepository.findByParentId(parentId).stream()
                .anyMatch(link -> workloadRepository.existsByTeacher_User_IdAndSchoolClass_Id(
                        me.id(), link.getStudent().getSchoolClass().getId()));
    }

    /** Дети родителя: администратор или сам родитель. */
    public boolean canViewChildrenOfParent(Long parentId) {
        AuthenticatedUser me = CurrentUser.get();
        return me.isSupervisor() || (me.hasRole(Roles.PARENT) && isParentProfileOf(parentId, me.id()));
    }

    /** Список учеников класса: администратор или учитель, который ведёт предмет в этом классе. */
    public boolean canViewClassStudents(Long classId) {
        AuthenticatedUser me = CurrentUser.get();
        return me.isSupervisor()
                || (me.hasRole(Roles.TEACHER) && workloadRepository.existsByTeacher_User_IdAndSchoolClass_Id(me.id(), classId));
    }

    private boolean teachesStudent(Long teacherUserId, Long studentId) {
        return studentRepository.findById(studentId)
                .map(student -> workloadRepository.existsByTeacher_User_IdAndSchoolClass_Id(
                        teacherUserId, student.getSchoolClass().getId()))
                .orElse(false);
    }

    private boolean isParentProfileOf(Long parentId, Long userId) {
        return parentRepository.findById(parentId)
                .map(Parent::getUser)
                .map(user -> user.getId().equals(userId))
                .orElse(false);
    }
}
