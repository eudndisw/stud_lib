package com.library.studentlibrary.controller;

import com.library.studentlibrary.config.SecurityConfig;
import com.library.studentlibrary.entity.Author;
import com.library.studentlibrary.exception.BusinessException;
import com.library.studentlibrary.service.AuthorService;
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

@WebMvcTest(AuthorController.class)
@Import(SecurityConfig.class)
class AuthorControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private AuthorService authorService;

    private static Author author() {
        Author author = new Author();
        author.setAuthorId(1);
        author.setFirstName("Іван");
        author.setLastName("Франко");
        return author;
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void list_librarian_ok() throws Exception {
        mockMvc.perform(get("/authors"))
                .andExpect(status().isOk())
                .andExpect(view().name("authors"))
                .andExpect(model().attributeExists("authors"));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void list_student_forbidden() throws Exception {
        mockMvc.perform(get("/authors")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void newForm_admin_ok() throws Exception {
        mockMvc.perform(get("/authors/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("author-form"))
                .andExpect(model().attribute("formAction", "/authors"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_valid_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/authors").with(csrf()).param("firstName", "Леся").param("lastName", "Українка"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authors"))
                .andExpect(flash().attribute("success", "Автора додано"));

        verify(authorService).create(any(Author.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_empty_showsValidationErrors() throws Exception {
        mockMvc.perform(post("/authors").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("author-form"))
                .andExpect(model().attributeHasFieldErrors("form", "firstName", "lastName"));

        verify(authorService, never()).create(any(Author.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_duplicate_showsBusinessError() throws Exception {
        when(authorService.create(any(Author.class))).thenThrow(new BusinessException("Такий автор уже існує!"));

        mockMvc.perform(post("/authors").with(csrf()).param("firstName", "Іван").param("lastName", "Франко"))
                .andExpect(status().isOk())
                .andExpect(view().name("author-form"))
                .andExpect(model().attribute("error", "Такий автор уже існує!"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void editForm_existingAuthor_ok() throws Exception {
        when(authorService.getById(1)).thenReturn(author());

        mockMvc.perform(get("/authors/1/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("author-form"))
                .andExpect(model().attribute("formAction", "/authors/1"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void editForm_unknownAuthor_redirectsWithError() throws Exception {
        when(authorService.getById(9)).thenThrow(new BusinessException("Автора не знайдено"));

        mockMvc.perform(get("/authors/9/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authors"))
                .andExpect(flash().attribute("error", "Автора не знайдено"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_valid_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/authors/1").with(csrf()).param("firstName", "Іван").param("lastName", "Франко"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authors"))
                .andExpect(flash().attribute("success", "Зміни збережено"));

        verify(authorService).update(eq(1), any(Author.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_invalid_showsValidationErrors() throws Exception {
        mockMvc.perform(post("/authors/1").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("author-form"))
                .andExpect(model().attributeHasFieldErrors("form", "firstName", "lastName"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_businessError_showsMessage() throws Exception {
        when(authorService.update(eq(1), any(Author.class))).thenThrow(new BusinessException("Такий автор уже існує!"));

        mockMvc.perform(post("/authors/1").with(csrf()).param("firstName", "Іван").param("lastName", "Франко"))
                .andExpect(status().isOk())
                .andExpect(view().name("author-form"))
                .andExpect(model().attribute("error", "Такий автор уже існує!"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_success_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/authors/1/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authors"))
                .andExpect(flash().attribute("success", "Автора видалено"));

        verify(authorService).delete(1);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_authorWithBooks_redirectsWithError() throws Exception {
        doThrow(new BusinessException("Не можна видалити автора, у якого є книги")).when(authorService).delete(1);

        mockMvc.perform(post("/authors/1/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Не можна видалити автора, у якого є книги"));
    }
}
