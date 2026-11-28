package com.library.studentlibrary.service;

import com.library.studentlibrary.dto.BookForm;
import com.library.studentlibrary.dto.UserForm;
import com.library.studentlibrary.entity.Author;
import com.library.studentlibrary.entity.Book;
import com.library.studentlibrary.entity.Category;
import com.library.studentlibrary.entity.IssuedBook;
import com.library.studentlibrary.entity.Role;
import com.library.studentlibrary.entity.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Логіка, вбудована в сутності та DTO форм. */
class EntityAndDtoTest {

    @Test
    void book_isAvailable_dependsOnAvailableQuantity() {
        Book book = new Book();
        assertFalse(book.isAvailable());          // кількість не задана
        book.setAvailableQuantity(0);
        assertFalse(book.isAvailable());
        book.setAvailableQuantity(2);
        assertTrue(book.isAvailable());
    }

    @Test
    void fullName_isFirstNamePlusLastName() {
        User user = new User();
        user.setFirstName("Іван");
        user.setLastName("Петренко");
        Author author = new Author();
        author.setFirstName("Тарас");
        author.setLastName("Шевченко");

        assertEquals("Іван Петренко", user.getFullName());
        assertEquals("Тарас Шевченко", author.getFullName());
    }

    @Test
    void issuedBook_isReturned_dependsOnReturnDate() {
        IssuedBook issue = new IssuedBook();
        assertFalse(issue.isReturned());
        issue.setReturnDate(LocalDate.now());
        assertTrue(issue.isReturned());
    }

    @Test
    void bookForm_from_copiesAllFields() {
        Author author = new Author();
        author.setAuthorId(4);
        Category category = new Category();
        category.setCategoryId(7);
        Book book = new Book();
        book.setTitle("Кобзар");
        book.setYear((short) 1840);
        book.setTotalQuantity(5);
        book.setAuthor(author);
        book.setCategory(category);

        BookForm form = BookForm.from(book);

        assertEquals("Кобзар", form.getTitle());
        assertEquals(1840, form.getYear());
        assertEquals(5, form.getTotalQuantity());
        assertEquals(4, form.getAuthorId());
        assertEquals(7, form.getCategoryId());
    }

    @Test
    void bookForm_from_bookWithoutAuthorAndCategory_hasNullIds() {
        Book book = new Book();
        book.setTitle("Без автора");

        BookForm form = BookForm.from(book);

        assertNull(form.getAuthorId());
        assertNull(form.getCategoryId());
        assertNull(form.getYear());
    }

    @Test
    void userForm_from_doesNotExposePassword() {
        Role role = new Role("STUDENT");
        role.setRoleId(3);
        User user = new User();
        user.setFirstName("Іван");
        user.setLastName("Петренко");
        user.setGroupName("ІО-45");
        user.setEmail("student@library.com");
        user.setPasswordHash("SECRET_HASH");
        user.setRole(role);

        UserForm form = UserForm.from(user);

        assertEquals("student@library.com", form.getEmail());
        assertEquals(3, form.getRoleId());
        assertNull(form.getPassword());
    }
}
