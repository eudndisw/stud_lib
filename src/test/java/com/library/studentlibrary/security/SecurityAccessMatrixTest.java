package com.library.studentlibrary.security;

import com.library.studentlibrary.config.SecurityConfig;
import com.library.studentlibrary.service.AuthorService;
import com.library.studentlibrary.service.BookService;
import com.library.studentlibrary.service.CategoryService;
import com.library.studentlibrary.service.IssuedBookService;
import com.library.studentlibrary.service.RoleService;
import com.library.studentlibrary.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Матриця доступу «роль × сторінка» для всіх контролерів.
 */
@WebMvcTest
@Import(SecurityConfig.class)
class SecurityAccessMatrixTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private BookService bookService;
    @MockBean private AuthorService authorService;
    @MockBean private CategoryService categoryService;
    @MockBean private UserService userService;
    @MockBean private RoleService roleService;
    @MockBean private IssuedBookService issuedBookService;

    @BeforeEach
    void stubPages() {
        when(bookService.search(anyString(), anyString(), anyString(), anyInt(), anyInt())).thenReturn(Page.empty());
        when(userService.search(anyString(), anyString(), anyString(), anyInt(), anyInt())).thenReturn(Page.empty());
    }

    @ParameterizedTest(name = "{0} відкриває {1}: очікується HTTP {2}")
    @CsvSource({
            // ---- студент ----
            "STUDENT, /books, 200",
            "STUDENT, /books/new, 403",
            "STUDENT, /users, 403",
            "STUDENT, /users/new, 403",
            "STUDENT, /authors, 403",
            "STUDENT, /categories, 403",
            "STUDENT, /issues, 403",
            // ---- бібліотекар ----
            "LIBRARIAN, /books, 200",
            "LIBRARIAN, /books/new, 403",
            "LIBRARIAN, /users, 200",
            "LIBRARIAN, /users/new, 403",
            "LIBRARIAN, /authors, 200",
            "LIBRARIAN, /authors/new, 403",
            "LIBRARIAN, /categories, 200",
            "LIBRARIAN, /categories/new, 403",
            "LIBRARIAN, /issues, 200",
            // ---- адміністратор ----
            "ADMIN, /books, 200",
            "ADMIN, /books/new, 200",
            "ADMIN, /users, 200",
            "ADMIN, /users/new, 200",
            "ADMIN, /authors, 200",
            "ADMIN, /authors/new, 200",
            "ADMIN, /categories, 200",
            "ADMIN, /categories/new, 200",
            "ADMIN, /issues, 200"
    })
    void pageAccess_dependsOnRole(String role, String url, int expectedStatus) throws Exception {
        mockMvc.perform(get(url).with(user("tester").roles(role)))
                .andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "без входу {0} перенаправляє на сторінку входу")
    @CsvSource({"/books", "/users", "/authors", "/categories", "/issues", "/profile"})
    void anonymousUser_isRedirectedToLogin(String url) throws Exception {
        mockMvc.perform(get(url))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }

    @ParameterizedTest(name = "{0} не може змінювати дані: POST {1}")
    @CsvSource({
            "STUDENT, /books/1/delete",
            "STUDENT, /users/1/delete",
            "LIBRARIAN, /books/1/delete",
            "LIBRARIAN, /users/1/delete",
            "LIBRARIAN, /authors/1/delete",
            "LIBRARIAN, /categories/1/delete",
            "STUDENT, /issues/1/return"
    })
    void modifyingRequests_areForbiddenForLowerRoles(String role, String url) throws Exception {
        mockMvc.perform(post(url).with(csrf()).with(user("tester").roles(role)))
                .andExpect(status().isForbidden());
    }

    @Test
    void loginPage_isPublic() throws Exception {
        mockMvc.perform(get("/login")).andExpect(status().isOk());
    }
}
