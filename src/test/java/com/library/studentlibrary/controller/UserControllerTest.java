package com.library.studentlibrary.controller;

import com.library.studentlibrary.config.SecurityConfig;
import com.library.studentlibrary.dto.UserForm;
import com.library.studentlibrary.entity.Role;
import com.library.studentlibrary.entity.User;
import com.library.studentlibrary.exception.BusinessException;
import com.library.studentlibrary.service.RoleService;
import com.library.studentlibrary.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(UserController.class)
@Import(SecurityConfig.class)
class UserControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private UserService userService;
    @MockBean private RoleService roleService;

    private static User reader() {
        User user = new User();
        user.setUserId(2);
        user.setFirstName("Іван");
        user.setLastName("Петренко");
        user.setGroupName("ІО-45");
        user.setEmail("student@library.com");
        user.setRole(new Role("STUDENT"));
        return user;
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void readersList_student_forbidden() throws Exception {
        mockMvc.perform(get("/users")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void readersList_librarian_ok() throws Exception {
        when(userService.search(anyString(), anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(new PageImpl<>(List.of(reader())));

        mockMvc.perform(get("/users").param("q", "іван").param("sort", "groupName"))
                .andExpect(status().isOk())
                .andExpect(view().name("users"))
                .andExpect(model().attributeExists("users"));

        verify(userService).search("іван", "groupName", "asc", 0, 10);
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void newReaderForm_librarian_forbidden() throws Exception {
        mockMvc.perform(get("/users/new")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createReader_invalidEmail_showsValidationError() throws Exception {
        mockMvc.perform(post("/users").with(csrf())
                        .param("firstName", "Іван").param("lastName", "Петренко")
                        .param("email", "not-an-email").param("password", "secret1").param("roleId", "3"))
                .andExpect(status().isOk())
                .andExpect(view().name("user-form"))
                .andExpect(model().attributeHasFieldErrors("form", "email"));

        verify(userService, never()).create(any(UserForm.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createReader_duplicateEmail_showsBusinessError() throws Exception {
        when(userService.create(any(UserForm.class)))
                .thenThrow(new BusinessException("Користувач з таким email вже існує!"));

        mockMvc.perform(post("/users").with(csrf())
                        .param("firstName", "Іван").param("lastName", "Петренко")
                        .param("email", "student@library.com").param("password", "secret1").param("roleId", "3"))
                .andExpect(status().isOk())
                .andExpect(view().name("user-form"))
                .andExpect(model().attribute("error", "Користувач з таким email вже існує!"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createReader_valid_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/users").with(csrf())
                        .param("firstName", "Іван").param("lastName", "Петренко")
                        .param("email", "ivan@library.com").param("password", "secret1").param("roleId", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attributeExists("success"));
    }

    @Test
    @WithMockUser(username = "admin@library.com", roles = "ADMIN")
    void deleteReader_passesCurrentUserToService() throws Exception {
        mockMvc.perform(post("/users/3/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attributeExists("success"));

        verify(userService).delete(3, "admin@library.com");
    }
}
