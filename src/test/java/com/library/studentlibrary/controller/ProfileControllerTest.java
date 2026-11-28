package com.library.studentlibrary.controller;

import com.library.studentlibrary.config.SecurityConfig;
import com.library.studentlibrary.entity.Book;
import com.library.studentlibrary.entity.IssuedBook;
import com.library.studentlibrary.entity.Role;
import com.library.studentlibrary.entity.User;
import com.library.studentlibrary.service.IssuedBookService;
import com.library.studentlibrary.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(ProfileController.class)
@Import(SecurityConfig.class)
class ProfileControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private UserService userService;
    @MockBean private IssuedBookService issuedBookService;

    @Test
    void profile_withoutLogin_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/profile"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }

    @Test
    @WithMockUser(username = "student@library.com", roles = "STUDENT")
    void profile_showsActiveBooksOfCurrentUser() throws Exception {
        User user = new User();
        user.setUserId(2);
        user.setFirstName("Іван");
        user.setLastName("Петренко");
        user.setEmail("student@library.com");
        user.setRole(new Role("STUDENT"));

        Book book = new Book();
        book.setBookId(10);
        book.setTitle("Кобзар");

        IssuedBook active = new IssuedBook();
        active.setIssueId(1);
        active.setUser(user);
        active.setBook(book);
        active.setIssueDate(LocalDate.of(2026, 11, 11));

        IssuedBook returned = new IssuedBook();
        returned.setIssueId(2);
        returned.setUser(user);
        returned.setBook(book);
        returned.setIssueDate(LocalDate.of(2026, 10, 1));
        returned.setReturnDate(LocalDate.of(2026, 10, 10));

        when(userService.getByEmail("student@library.com")).thenReturn(user);
        when(issuedBookService.getUserIssues(2)).thenReturn(List.of(active, returned));

        mockMvc.perform(get("/profile"))
                .andExpect(status().isOk())
                .andExpect(view().name("profile"))
                .andExpect(model().attribute("active", 1L))
                .andExpect(model().attribute("limit", IssuedBookService.MAX_ACTIVE_ISSUES));
    }
}
