package com.lab.school.integration;

import com.lab.school.entity.User;
import com.lab.school.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР3: аутентификация, ролевая модель и логика, зависящая от текущего пользователя.
 */
class SecurityIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    UserRepository userRepository;

    // ---------------------------------------------------------------- аутентификация

    @Test
    void requestWithoutToken_returns401() throws Exception {
        mvc.perform(get("/api/users").with(anonymous()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void swaggerIsPublic() throws Exception {
        mvc.perform(get("/v3/api-docs").with(anonymous())).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- пароли

    @Test
    void createdUser_passwordIsHashedWithBcrypt_andNeverReturned() throws Exception {
        String username = unique("secure");
        String body = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(map("username", username, "fullName", "Secure User",
                                "email", username + "@test.local", "role", "STUDENT", "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(PASSWORD).doesNotContain("$2a$");

        User stored = userRepository.findByUsername(username).orElseThrow();
        assertThat(stored.getPasswordHash()).startsWith("$2a$").isNotEqualTo(PASSWORD);
    }

    @Test
    void weakPassword_returns400() throws Exception {
        String username = unique("weak");
        postJson("/api/users", map("username", username, "fullName", "Weak", "email", username + "@test.local",
                "role", "STUDENT", "password", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    // ---------------------------------------------------------------- создание пользователей — только SUPERVISOR

    @Test
    void onlySupervisorCreatesUsers() throws Exception {
        long teacherUserId = createUser("TEACHER");
        String username = unique("x");
        mvc.perform(post("/api/users").with(as(teacherUserId, "TEACHER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(map("username", username, "fullName", "X",
                                "email", username + "@test.local", "role", "SUPERVISOR", "password", PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void me_returnsCurrentUser_andUserCannotReadOthers() throws Exception {
        long studentUserId = createUser("STUDENT");
        long otherUserId = createUser("STUDENT");

        mvc.perform(get("/api/users/me").with(as(studentUserId, "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(studentUserId));
        mvc.perform(get("/api/users/{id}", studentUserId).with(as(studentUserId, "STUDENT")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/users/{id}", otherUserId).with(as(studentUserId, "STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void changeOwnPassword_requiresCurrentPassword() throws Exception {
        long userId = createUser("PARENT");
        mvc.perform(put("/api/users/me/password").with(as(userId, "PARENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(map("currentPassword", "wrong",
                                "newPassword", "NewPassw0rd"))))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/users/me/password").with(as(userId, "PARENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(map("currentPassword", PASSWORD,
                                "newPassword", "NewPassw0rd"))))
                .andExpect(status().isNoContent());
    }

    // ---------------------------------------------------------------- динамическая логика по текущему пользователю

    @Test
    void teacherSeesOnlyStudentsOfOwnClasses_andTheirParents() throws Exception {
        long subjectId = createSubject();
        long ownClass = createClass(7);
        long foreignClass = createClass(8);
        long teacherId = createTeacher(subjectId);
        long teacherUserId = userIdOfTeacher(teacherId);
        addWorkload(teacherId, ownClass, subjectId);
        long ownStudent = createStudent(ownClass);
        long foreignStudent = createStudent(foreignClass);
        long parentId = createParent();
        linkParent(ownStudent, parentId, "MOTHER");

        mvc.perform(get("/api/students/{id}", ownStudent).with(as(teacherUserId, "TEACHER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/students/{id}/parents", ownStudent).with(as(teacherUserId, "TEACHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].parentId", hasItem((int) parentId)));
        mvc.perform(get("/api/classes/{id}/students", ownClass).with(as(teacherUserId, "TEACHER")))
                .andExpect(status().isOk());

        mvc.perform(get("/api/students/{id}", foreignStudent).with(as(teacherUserId, "TEACHER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/students/{id}/parents", foreignStudent).with(as(teacherUserId, "TEACHER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/classes/{id}/students", foreignClass).with(as(teacherUserId, "TEACHER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void parentSeesOnlyOwnChildren_studentSeesOnlySelf() throws Exception {
        long classId = createClass(5);
        long child = createStudent(classId);
        long stranger = createStudent(classId);
        long parentId = createParent();
        long parentUserId = userIdOfParent(parentId);
        long childUserId = userIdOfStudent(child);
        linkParent(child, parentId, "FATHER");

        mvc.perform(get("/api/students/{id}", child).with(as(parentUserId, "PARENT"))).andExpect(status().isOk());
        mvc.perform(get("/api/parents/{id}/children", parentId).with(as(parentUserId, "PARENT"))).andExpect(status().isOk());
        mvc.perform(get("/api/students/{id}", stranger).with(as(parentUserId, "PARENT"))).andExpect(status().isForbidden());

        mvc.perform(get("/api/students/{id}", child).with(as(childUserId, "STUDENT"))).andExpect(status().isOk());
        mvc.perform(get("/api/students/{id}", stranger).with(as(childUserId, "STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/students").with(as(childUserId, "STUDENT"))).andExpect(status().isForbidden());
    }

    @Test
    void parentGetsTeacherContacts() throws Exception {
        long teacherId = createTeacher(createSubject());
        long parentUserId = userIdOfParent(createParent());
        mvc.perform(get("/api/teachers/{id}", teacherId).with(as(parentUserId, "PARENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").exists());
    }

    // ---------------------------------------------------------------- внутренний API: только сервисный токен

    @Test
    void internalVerify_requiresServiceRole_andChecksPassword() throws Exception {
        long userId = createUser("TEACHER");
        String username = userRepository.findById(userId).orElseThrow().getUsername();

        mvc.perform(post("/internal/auth/verify").with(as(userId, "TEACHER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(map("username", username, "password", PASSWORD))))
                .andExpect(status().isForbidden());

        postJson("/internal/auth/verify", map("username", username, "password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.roles[0]").value("TEACHER"));
        postJson("/internal/auth/verify", map("username", username, "password", "Wrong-pass1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.userId").doesNotExist());
        postJson("/internal/auth/verify", map("username", "no-such-user", "password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));
    }
}
