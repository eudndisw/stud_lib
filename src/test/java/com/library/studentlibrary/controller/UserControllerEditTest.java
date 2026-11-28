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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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

/** Редагування та видалення читача. */
@WebMvcTest(UserController.class)
@Import(SecurityConfig.class)
class UserControllerEditTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private UserService userService;
    @MockBean private RoleService roleService;

    private static User reader() {
        User user = new User();
        user.setUserId(2);
        user.setFirstName("Іван");
        user.setLastName("Петренко");
        user.setEmail("student@library.com");
        Role role = new Role("STUDENT");
        role.setRoleId(3);
        user.setRole(role);
        return user;
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void editForm_existingReader_ok() throws Exception {
        when(userService.getById(2)).thenReturn(reader());

        mockMvc.perform(get("/users/2/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("user-form"))
                .andExpect(model().attribute("creating", false))
                .andExpect(model().attribute("formAction", "/users/2"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void editForm_unknownReader_redirectsWithError() throws Exception {
        when(userService.getById(9)).thenThrow(new BusinessException("Користувача не знайдено"));

        mockMvc.perform(get("/users/9/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attribute("error", "Користувача не знайдено"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void newForm_admin_showsCreationMode() throws Exception {
        mockMvc.perform(get("/users/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("user-form"))
                .andExpect(model().attribute("creating", true));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_valid_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/users/2").with(csrf())
                        .param("firstName", "Іван").param("lastName", "Петренко")
                        .param("email", "student@library.com").param("roleId", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attribute("success", "Зміни збережено"));

        verify(userService).update(eq(2), any(UserForm.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_invalidEmail_showsValidationError() throws Exception {
        mockMvc.perform(post("/users/2").with(csrf())
                        .param("firstName", "Іван").param("lastName", "Петренко")
                        .param("email", "bad").param("roleId", "3"))
                .andExpect(status().isOk())
                .andExpect(view().name("user-form"))
                .andExpect(model().attributeHasFieldErrors("form", "email"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_businessError_showsMessage() throws Exception {
        when(userService.update(eq(2), any(UserForm.class)))
                .thenThrow(new BusinessException("Користувач з таким email вже існує!"));

        mockMvc.perform(post("/users/2").with(csrf())
                        .param("firstName", "Іван").param("lastName", "Петренко")
                        .param("email", "other@library.com").param("roleId", "3"))
                .andExpect(status().isOk())
                .andExpect(view().name("user-form"))
                .andExpect(model().attribute("error", "Користувач з таким email вже існує!"));
    }

    @Test
    @WithMockUser(username = "admin@library.com", roles = "ADMIN")
    void delete_readerWithHistory_redirectsWithError() throws Exception {
        doThrow(new BusinessException("Не можна видалити читача, для якого є записи про видачі"))
                .when(userService).delete(2, "admin@library.com");

        mockMvc.perform(post("/users/2/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attribute("error", "Не можна видалити читача, для якого є записи про видачі"));
    }
}
