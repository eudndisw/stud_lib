package com.library.studentlibrary.service;

import com.library.studentlibrary.dto.BookForm;
import com.library.studentlibrary.entity.Author;
import com.library.studentlibrary.entity.Book;
import com.library.studentlibrary.entity.Category;
import com.library.studentlibrary.entity.IssuedBook;
import com.library.studentlibrary.entity.Role;
import com.library.studentlibrary.entity.User;
import com.library.studentlibrary.exception.BusinessException;
import com.library.studentlibrary.repository.AuthorRepository;
import com.library.studentlibrary.repository.BookRepository;
import com.library.studentlibrary.repository.CategoryRepository;
import com.library.studentlibrary.repository.IssuedBookRepository;
import com.library.studentlibrary.repository.RoleRepository;
import com.library.studentlibrary.repository.UserRepository;
import com.library.studentlibrary.service.impl.AuthorServiceImpl;
import com.library.studentlibrary.service.impl.BookServiceImpl;
import com.library.studentlibrary.service.impl.CategoryServiceImpl;
import com.library.studentlibrary.service.impl.IssuedBookServiceImpl;
import com.library.studentlibrary.service.impl.RoleServiceImpl;
import com.library.studentlibrary.service.impl.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Допоміжні та граничні сценарії сервісів. */
@ExtendWith(MockitoExtension.class)
class ServiceEdgeCaseTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private IssuedBookRepository issuedBookRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthorRepository authorRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BookRepository bookRepository;

    @InjectMocks private UserServiceImpl userService;
    @InjectMocks private AuthorServiceImpl authorService;
    @InjectMocks private CategoryServiceImpl categoryService;
    @InjectMocks private RoleServiceImpl roleService;
    @InjectMocks private IssuedBookServiceImpl issuedBookService;
    @InjectMocks private BookServiceImpl bookService;

    private static Author author(Integer id, String first, String last) {
        Author author = new Author();
        author.setAuthorId(id);
        author.setFirstName(first);
        author.setLastName(last);
        return author;
    }

    // ---------- користувачі та ролі ----------

    @Test
    void getByEmail_normalizesEmail() {
        User user = new User();
        user.setEmail("a@b.com");
        when(userRepository.findByEmail("a@b.com")).thenReturn(Optional.of(user));

        assertSame(user, userService.getByEmail("  A@B.com "));
    }

    @Test
    void getByEmail_unknown_throws() {
        when(userRepository.findByEmail("x@y.com")).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> userService.getByEmail("x@y.com"));
    }

    @Test
    void getAllUsers_returnsRepositoryResult() {
        User user = new User();
        when(userRepository.findAll(any(Sort.class))).thenReturn(List.of(user));

        assertEquals(List.of(user), userService.getAllUsers());
    }

    @Test
    void getAllRoles_returnsRepositoryResult() {
        List<Role> roles = List.of(new Role("ADMIN"), new Role("STUDENT"));
        when(roleRepository.findAll(any(Sort.class))).thenReturn(roles);

        assertEquals(roles, roleService.getAllRoles());
    }

    // ---------- видачі ----------

    @Test
    void getActiveIssues_returnsRepositoryResult() {
        List<IssuedBook> issues = List.of(new IssuedBook());
        when(issuedBookRepository.findByReturnDateIsNullOrderByIssueDateDescIssueIdDesc()).thenReturn(issues);

        assertEquals(issues, issuedBookService.getActiveIssues());
    }

    @Test
    void getUserIssues_returnsHistoryOfReader() {
        List<IssuedBook> issues = List.of(new IssuedBook(), new IssuedBook());
        when(issuedBookRepository.findByUserUserIdOrderByIssueDateDescIssueIdDesc(2)).thenReturn(issues);

        assertEquals(2, issuedBookService.getUserIssues(2).size());
    }

    // ---------- автори та категорії ----------

    @Test
    void createAuthor_trimsNames_andSaves() {
        when(authorRepository.findByFirstNameIgnoreCaseAndLastNameIgnoreCase("Леся", "Українка"))
                .thenReturn(Optional.empty());
        when(authorRepository.save(any(Author.class))).then(returnsFirstArg());

        Author saved = authorService.create(author(null, " Леся ", " Українка "));

        assertEquals("Леся", saved.getFirstName());
        assertEquals("Українка", saved.getLastName());
    }

    @Test
    void updateAuthor_keepingOwnName_isAllowed() {
        Author existing = author(1, "Іван", "Франко");
        when(authorRepository.findById(1)).thenReturn(Optional.of(existing));
        when(authorRepository.findByFirstNameIgnoreCaseAndLastNameIgnoreCase("Іван", "Франко"))
                .thenReturn(Optional.of(existing));
        when(authorRepository.save(any(Author.class))).then(returnsFirstArg());

        Author saved = authorService.update(1, author(null, "Іван", "Франко"));

        assertEquals("Франко", saved.getLastName());
    }

    @Test
    void createCategory_trimsName_andSaves() {
        Category form = new Category();
        form.setCategoryName("  Поезія ");
        when(categoryRepository.findByCategoryNameIgnoreCase("Поезія")).thenReturn(Optional.empty());
        when(categoryRepository.save(any(Category.class))).then(returnsFirstArg());

        assertEquals("Поезія", categoryService.create(form).getCategoryName());
    }

    // ---------- книги ----------

    @Test
    void getBookById_unknown_throws() {
        when(bookRepository.findById(99)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> bookService.getById(99));
    }

    @Test
    void createBook_unknownAuthor_throws() {
        BookForm form = new BookForm();
        form.setTitle("Кобзар");
        form.setYear(1840);
        form.setTotalQuantity(1);
        form.setAuthorId(9);
        when(authorRepository.findById(9)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> bookService.create(form));
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void getAvailableBooks_returnsOnlyBooksWithCopies() {
        Book book = new Book();
        when(bookRepository.findByAvailableQuantityGreaterThanOrderByTitleAsc(0)).thenReturn(List.of(book));

        assertEquals(List.of(book), bookService.getAvailableBooks());
    }

    @Test
    void getHolders_forEmptyList_doesNotQueryDatabase() {
        Map<Integer, List<String>> holders = bookService.getHolders(List.of());

        assertTrue(holders.isEmpty());
        verifyNoInteractions(issuedBookRepository);
    }
}
