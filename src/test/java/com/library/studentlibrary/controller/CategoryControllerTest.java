package com.library.studentlibrary.controller;

import com.library.studentlibrary.config.SecurityConfig;
import com.library.studentlibrary.entity.Category;
import com.library.studentlibrary.exception.BusinessException;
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

@WebMvcTest(CategoryController.class)
@Import(SecurityConfig.class)
class CategoryControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private CategoryService categoryService;

    private static Category category() {
        Category category = new Category();
        category.setCategoryId(1);
        category.setCategoryName("Поезія");
        return category;
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void list_librarian_ok() throws Exception {
        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(view().name("categories"))
                .andExpect(model().attributeExists("categories"));
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void list_student_forbidden() throws Exception {
        mockMvc.perform(get("/categories")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void newForm_admin_ok() throws Exception {
        mockMvc.perform(get("/categories/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("category-form"))
                .andExpect(model().attribute("formAction", "/categories"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_valid_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/categories").with(csrf()).param("categoryName", "Проза"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"))
                .andExpect(flash().attribute("success", "Категорію додано"));

        verify(categoryService).create(any(Category.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_empty_showsValidationError() throws Exception {
        mockMvc.perform(post("/categories").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("category-form"))
                .andExpect(model().attributeHasFieldErrors("form", "categoryName"));

        verify(categoryService, never()).create(any(Category.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_duplicate_showsBusinessError() throws Exception {
        when(categoryService.create(any(Category.class)))
                .thenThrow(new BusinessException("Категорія з такою назвою вже існує!"));

        mockMvc.perform(post("/categories").with(csrf()).param("categoryName", "Поезія"))
                .andExpect(status().isOk())
                .andExpect(view().name("category-form"))
                .andExpect(model().attribute("error", "Категорія з такою назвою вже існує!"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void editForm_existingCategory_ok() throws Exception {
        when(categoryService.getById(1)).thenReturn(category());

        mockMvc.perform(get("/categories/1/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("category-form"))
                .andExpect(model().attribute("formAction", "/categories/1"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void editForm_unknownCategory_redirectsWithError() throws Exception {
        when(categoryService.getById(9)).thenThrow(new BusinessException("Категорію не знайдено"));

        mockMvc.perform(get("/categories/9/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"))
                .andExpect(flash().attribute("error", "Категорію не знайдено"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_valid_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/categories/1").with(csrf()).param("categoryName", "Нова назва"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"))
                .andExpect(flash().attribute("success", "Зміни збережено"));

        verify(categoryService).update(eq(1), any(Category.class));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_invalid_showsValidationError() throws Exception {
        mockMvc.perform(post("/categories/1").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("category-form"))
                .andExpect(model().attributeHasFieldErrors("form", "categoryName"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_businessError_showsMessage() throws Exception {
        when(categoryService.update(eq(1), any(Category.class)))
                .thenThrow(new BusinessException("Категорія з такою назвою вже існує!"));

        mockMvc.perform(post("/categories/1").with(csrf()).param("categoryName", "Проза"))
                .andExpect(status().isOk())
                .andExpect(view().name("category-form"))
                .andExpect(model().attribute("error", "Категорія з такою назвою вже існує!"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_success_redirectsWithSuccessMessage() throws Exception {
        mockMvc.perform(post("/categories/1/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categories"))
                .andExpect(flash().attribute("success", "Категорію видалено"));

        verify(categoryService).delete(1);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_categoryWithBooks_redirectsWithError() throws Exception {
        doThrow(new BusinessException("Не можна видалити категорію, до якої належать книги"))
                .when(categoryService).delete(1);

        mockMvc.perform(post("/categories/1/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Не можна видалити категорію, до якої належать книги"));
    }
}
