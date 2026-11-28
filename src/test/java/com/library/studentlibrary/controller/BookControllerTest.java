package com.library.studentlibrary.controller;

import com.library.studentlibrary.config.SecurityConfig;
import com.library.studentlibrary.dto.BookForm;
import com.library.studentlibrary.entity.Book;
import com.library.studentlibrary.exception.BusinessException;
import com.library.studentlibrary.service.AuthorService;
import com.library.studentlibrary.service.BookService;
import com.library.studentlibrary.service.CategoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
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

/** Компонентні тести: BookController + Spring Security + шаблони Thymeleaf. */
@WebMvcTest(BookController.class)
@Import(SecurityConfig.class)
class BookControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private BookService bookService;
    @MockBean private AuthorService authorService;
    @MockBean private CategoryService categoryService;

    private static Book book() {
        Book book = new Book();
        book.setBookId(1);
        book.setTitle("Кобзар");
        book.setYear((short) 1840);
        book.setTotalQuantity(3);
        book.setAvailableQuantity(3);
        return book;
    }

    private void stubCatalog() {
        when(bookService.search(anyString(), anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(new PageImpl<>(List.of(book())));
    }

    @Test
    void catalog_withoutLogin_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/books"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void catalog_student_seesCatalog_withoutReaderNames() throws Exception {
        stubCatalog();

        mockMvc.perform(get("/books"))
                .andExpect(status().isOk())
                .andExpect(view().name("books"))
                .andExpect(model().attributeExists("books"));

        verify(bookService, never()).getHolders(any());
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void catalog_librarian_loadsReaderNames() throws Exception {
        stubCatalog();
        when(bookService.getHolders(any())).thenReturn(Map.of());

        mockMvc.perform(get("/books")).andExpect(status().isOk());

        verify(bookService).getHolders(any());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void catalog_passesSearchSortAndPagingParameters() throws Exception {
        stubCatalog();

        mockMvc.perform(get("/books")
                        .param("q", "кобзар").param("sort", "author").param("dir", "desc")
                        .param("page", "2").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("q", "кобзар"))
                .andExpect(model().attribute("sort", "author"));

        verify(bookService).search("кобзар", "author", "desc", 2, 20);
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void newBookForm_librarian_forbidden() throws Exception {
        mockMvc.perform(get("/books/new")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void newBookForm_admin_ok() throws Exception {
        mockMvc.perform(get("/books/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("book-form"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createBook_emptyForm_showsValidationErrors() throws Exception {
        mockMvc.perform(post("/books").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("book-form"))
                .andExpect(model().attributeHasFieldErrors("form", "title", "year", "totalQuantity"));

        verify(bookService, never()).create(any(BookForm.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createBook_validForm_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/books").with(csrf())
                        .param("title", "Кобзар").param("year", "1840").param("totalQuantity", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/books"))
                .andExpect(flash().attributeExists("success"));

        verify(bookService).create(any(BookForm.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createBook_businessError_staysOnFormWithMessage() throws Exception {
        when(bookService.create(any(BookForm.class))).thenThrow(new BusinessException("Автора не знайдено"));

        mockMvc.perform(post("/books").with(csrf())
                        .param("title", "Кобзар").param("year", "1840").param("totalQuantity", "3"))
                .andExpect(status().isOk())
                .andExpect(view().name("book-form"))
                .andExpect(model().attribute("error", "Автора не знайдено"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createBook_withoutCsrfToken_forbidden() throws Exception {
        mockMvc.perform(post("/books")
                        .param("title", "Кобзар").param("year", "1840").param("totalQuantity", "3"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void deleteBook_businessError_redirectsWithErrorMessage() throws Exception {
        doThrow(new BusinessException("Не можна видалити книгу, для якої є записи про видачу"))
                .when(bookService).delete(5);

        mockMvc.perform(post("/books/5/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/books"))
                .andExpect(flash().attribute("error", "Не можна видалити книгу, для якої є записи про видачу"));
    }
}
