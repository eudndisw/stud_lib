package com.library.studentlibrary.controller;

import com.library.studentlibrary.config.SecurityConfig;
import com.library.studentlibrary.exception.BusinessException;
import com.library.studentlibrary.service.BookService;
import com.library.studentlibrary.service.IssuedBookService;
import com.library.studentlibrary.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(IssuedBookController.class)
@Import(SecurityConfig.class)
class IssuedBookControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private IssuedBookService issuedBookService;
    @MockBean private UserService userService;
    @MockBean private BookService bookService;

    @Test
    @WithMockUser(roles = "STUDENT")
    void issuesPage_student_forbidden() throws Exception {
        mockMvc.perform(get("/issues")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void issuesPage_librarian_showsLimit() throws Exception {
        mockMvc.perform(get("/issues"))
                .andExpect(status().isOk())
                .andExpect(view().name("issues"))
                .andExpect(model().attribute("limit", IssuedBookService.MAX_ACTIVE_ISSUES));
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void issueBook_success_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/issues/issue").with(csrf()).param("userId", "1").param("bookId", "10"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/issues"))
                .andExpect(flash().attribute("success", "Книга видана успішно"));

        verify(issuedBookService).issueBook(1, 10);
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void issueBook_limitExceeded_redirectsWithErrorMessage() throws Exception {
        doThrow(new BusinessException("Перевищено ліміт 5 книг!")).when(issuedBookService).issueBook(1, 10);

        mockMvc.perform(post("/issues/issue").with(csrf()).param("userId", "1").param("bookId", "10"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/issues"))
                .andExpect(flash().attribute("error", "Перевищено ліміт 5 книг!"));
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void returnBook_success_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/issues/7/return").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("success", "Книгу повернено"));

        verify(issuedBookService).returnBook(7);
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void issueBook_student_forbidden() throws Exception {
        mockMvc.perform(post("/issues/issue").with(csrf()).param("userId", "1").param("bookId", "10"))
                .andExpect(status().isForbidden());
    }
}
