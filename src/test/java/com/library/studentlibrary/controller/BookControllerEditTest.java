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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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

/** Редагування книги: форма та збереження змін. */
@WebMvcTest(BookController.class)
@Import(SecurityConfig.class)
class BookControllerEditTest {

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

    @Test
    @WithMockUser(roles = "ADMIN")
    void editForm_existingBook_ok() throws Exception {
        when(bookService.getById(1)).thenReturn(book());

        mockMvc.perform(get("/books/1/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("book-form"))
                .andExpect(model().attribute("formAction", "/books/1"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void editForm_unknownBook_redirectsWithError() throws Exception {
        when(bookService.getById(9)).thenThrow(new BusinessException("Книгу не знайдено"));

        mockMvc.perform(get("/books/9/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/books"))
                .andExpect(flash().attribute("error", "Книгу не знайдено"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_invalid_showsValidationErrors() throws Exception {
        mockMvc.perform(post("/books/1").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("book-form"))
                .andExpect(model().attributeHasFieldErrors("form", "title", "year", "totalQuantity"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_valid_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/books/1").with(csrf())
                        .param("title", "Кобзар").param("year", "1840").param("totalQuantity", "5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/books"))
                .andExpect(flash().attribute("success", "Зміни збережено"));

        verify(bookService).update(eq(1), any(BookForm.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_businessError_staysOnFormWithMessage() throws Exception {
        when(bookService.update(eq(1), any(BookForm.class)))
                .thenThrow(new BusinessException("Загальна кількість не може бути меншою за кількість виданих примірників (3)"));

        mockMvc.perform(post("/books/1").with(csrf())
                        .param("title", "Кобзар").param("year", "1840").param("totalQuantity", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("book-form"))
                .andExpect(model().attribute("error",
                        "Загальна кількість не може бути меншою за кількість виданих примірників (3)"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void deleteBook_success_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/books/1/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/books"))
                .andExpect(flash().attribute("success", "Книгу видалено"));

        verify(bookService).delete(1);
    }
}
