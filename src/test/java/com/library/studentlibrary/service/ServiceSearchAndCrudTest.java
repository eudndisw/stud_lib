package com.library.studentlibrary.service;

import com.library.studentlibrary.dto.BookForm;
import com.library.studentlibrary.dto.UserForm;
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
import com.library.studentlibrary.service.impl.CustomUserDetailsService;
import com.library.studentlibrary.service.impl.IssuedBookServiceImpl;
import com.library.studentlibrary.service.impl.UserServiceImpl;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Пошук, сортування та CRUD-сценарії сервісів. */
@ExtendWith(MockitoExtension.class)
class ServiceSearchAndCrudTest {

    @Mock private BookRepository bookRepository;
    @Mock private AuthorRepository authorRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private IssuedBookRepository issuedBookRepository;
    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @Captor private ArgumentCaptor<Specification<Book>> bookSpecCaptor;
    @Captor private ArgumentCaptor<Specification<User>> userSpecCaptor;
    @Captor private ArgumentCaptor<Pageable> pageableCaptor;

    @InjectMocks private BookServiceImpl bookService;
    @InjectMocks private UserServiceImpl userService;
    @InjectMocks private AuthorServiceImpl authorService;
    @InjectMocks private CategoryServiceImpl categoryService;
    @InjectMocks private IssuedBookServiceImpl issuedBookService;
    @InjectMocks private CustomUserDetailsService detailsService;

    // ---------- допоміжні методи ----------

    private Pageable searchBooks(String query, String sort, String dir) {
        when(bookRepository.findAll(ArgumentMatchers.<Specification<Book>>any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        bookService.search(query, sort, dir, 0, 10);
        verify(bookRepository).findAll(bookSpecCaptor.capture(), pageableCaptor.capture());
        return pageableCaptor.getValue();
    }

    private Pageable searchUsers(String query, String sort, String dir) {
        when(userRepository.findAll(ArgumentMatchers.<Specification<User>>any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        userService.search(query, sort, dir, 0, 10);
        verify(userRepository).findAll(userSpecCaptor.capture(), pageableCaptor.capture());
        return pageableCaptor.getValue();
    }

    private static Sort.Order firstOrder(Pageable pageable) {
        return pageable.getSort().iterator().next();
    }

    private static UserForm userForm(String email, String password) {
        UserForm form = new UserForm();
        form.setFirstName("Іван");
        form.setLastName("Петренко");
        form.setEmail(email);
        form.setPassword(password);
        form.setRoleId(3);
        return form;
    }

    private static User user(int id, String email) {
        User user = new User();
        user.setUserId(id);
        user.setEmail(email);
        user.setPasswordHash("OLD_HASH");
        return user;
    }

    private static Book book(int id, int total, int available) {
        Book book = new Book();
        book.setBookId(id);
        book.setTotalQuantity(total);
        book.setAvailableQuantity(available);
        return book;
    }

    private static BookForm bookForm(int total) {
        BookForm form = new BookForm();
        form.setTitle("Кобзар");
        form.setYear(1840);
        form.setTotalQuantity(total);
        return form;
    }

    private static Category category(Integer id, String name) {
        Category category = new Category();
        category.setCategoryId(id);
        category.setCategoryName(name);
        return category;
    }

    private static Author author(Integer id, String first, String last) {
        Author author = new Author();
        author.setAuthorId(id);
        author.setFirstName(first);
        author.setLastName(last);
        return author;
    }

    // ---------- сортування книг ----------

    @Test
    void bookSearch_sortByYear_usesYearProperty() {
        Pageable pageable = searchBooks("", "year", "desc");

        assertEquals("year", firstOrder(pageable).getProperty());
        assertTrue(firstOrder(pageable).isDescending());
    }

    @Test
    void bookSearch_nullSortAndDirection_fallsBackToTitleAscending() {
        Pageable pageable = searchBooks("", null, null);

        assertEquals("title", firstOrder(pageable).getProperty());
        assertTrue(firstOrder(pageable).isAscending());
    }

    // ---------- побудова умов пошуку книг ----------

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void bookSearch_specification_buildsLikeConditionForEveryWordAndField() {
        searchBooks("Кобзар Шевченко", "title", "asc");
        Specification<Book> spec = bookSpecCaptor.getValue();

        Root<Book> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Join<Book, Author> authorJoin = mock(Join.class);
        Join<Book, Category> categoryJoin = mock(Join.class);
        when(root.<Book, Author>join("author", JoinType.LEFT)).thenReturn(authorJoin);
        when(root.<Book, Category>join("category", JoinType.LEFT)).thenReturn(categoryJoin);

        spec.toPredicate(root, query, cb);

        // 2 слова × 4 поля (назва, ім’я автора, прізвище автора, категорія)
        verify(cb, times(8)).like(ArgumentMatchers.<Expression<String>>any(), anyString(), eq('\\'));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void bookSearch_blankQuery_specificationAcceptsEverything() {
        searchBooks("   ", "title", "asc");
        Specification<Book> spec = bookSpecCaptor.getValue();
        Root<Book> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        spec.toPredicate(root, query, cb);

        verify(cb).conjunction();
    }

    // ---------- сортування та пошук читачів ----------

    @Test
    void userSearch_sortByFirstName_usesFirstName() {
        assertEquals("firstName", firstOrder(searchUsers("", "firstName", "asc")).getProperty());
    }

    @Test
    void userSearch_sortByGroup_usesGroupName() {
        assertEquals("groupName", firstOrder(searchUsers("", "groupName", "desc")).getProperty());
    }

    @Test
    void userSearch_unknownOrNullSort_fallsBackToLastName() {
        assertEquals("lastName", firstOrder(searchUsers("", null, null)).getProperty());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void userSearch_specification_buildsLikeConditionForEveryWordAndField() {
        searchUsers("Іван ІО-45", "lastName", "asc");
        Specification<User> spec = userSpecCaptor.getValue();
        Root<User> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        spec.toPredicate(root, query, cb);

        // 2 слова × 4 поля (ім’я, прізвище, група, email)
        verify(cb, times(8)).like(ArgumentMatchers.<Expression<String>>any(), anyString(), eq('\\'));
    }

    // ---------- користувачі ----------

    @Test
    void getUserById_found_returnsUser() {
        User user = user(5, "a@b.com");
        when(userRepository.findById(5)).thenReturn(Optional.of(user));

        assertSame(user, userService.getById(5));
    }

    @Test
    void getUserById_unknown_throws() {
        when(userRepository.findById(5)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> userService.getById(5));
    }

    @Test
    void updateUser_withNewPassword_hashesIt() {
        User existing = user(5, "ivan@library.com");
        when(userRepository.findById(5)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail("ivan@library.com")).thenReturn(Optional.empty());
        when(roleRepository.findById(3)).thenReturn(Optional.of(new Role("STUDENT")));
        when(passwordEncoder.encode("newpass1")).thenReturn("NEW_HASH");
        when(userRepository.save(any(User.class))).then(returnsFirstArg());

        User saved = userService.update(5, userForm("ivan@library.com", "newpass1"));

        assertEquals("NEW_HASH", saved.getPasswordHash());
    }

    @Test
    void updateUser_shortNewPassword_throws() {
        when(userRepository.findById(5)).thenReturn(Optional.of(user(5, "ivan@library.com")));
        when(userRepository.findByEmail("ivan@library.com")).thenReturn(Optional.empty());
        when(roleRepository.findById(3)).thenReturn(Optional.of(new Role("STUDENT")));

        assertThrows(BusinessException.class, () -> userService.update(5, userForm("ivan@library.com", "123")));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateUser_unknownRole_throws() {
        when(userRepository.findById(5)).thenReturn(Optional.of(user(5, "ivan@library.com")));
        when(userRepository.findByEmail("ivan@library.com")).thenReturn(Optional.empty());
        when(roleRepository.findById(3)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> userService.update(5, userForm("ivan@library.com", "")));
    }

    @Test
    void createUser_unknownRole_throws() {
        when(userRepository.existsByEmail("ivan@library.com")).thenReturn(false);
        when(roleRepository.findById(3)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> userService.create(userForm("ivan@library.com", "secret1")));
        verify(userRepository, never()).save(any(User.class));
    }

    // ---------- вхід ----------

    @Test
    void loadUser_nullEmail_throwsUsernameNotFound() {
        when(userRepository.findByEmail("")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> detailsService.loadUserByUsername(null));
    }

    // ---------- видачі: «не знайдено» ----------

    @Test
    void issueBook_unknownUser_throws() {
        when(userRepository.findById(1)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> issuedBookService.issueBook(1, 10));
    }

    @Test
    void issueBook_unknownBook_throws() {
        when(userRepository.findById(1)).thenReturn(Optional.of(user(1, "a@b.com")));
        when(bookRepository.findByIdForUpdate(10)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> issuedBookService.issueBook(1, 10));
    }

    @Test
    void returnBook_unknownIssue_throws() {
        when(issuedBookRepository.findById(7)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> issuedBookService.returnBook(7));
    }

    @Test
    void returnBook_bookMissing_throws() {
        IssuedBook issue = new IssuedBook();
        issue.setIssueId(7);
        issue.setBook(book(10, 3, 2));
        issue.setIssueDate(LocalDate.now());
        when(issuedBookRepository.findById(7)).thenReturn(Optional.of(issue));
        when(bookRepository.findByIdForUpdate(10)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> issuedBookService.returnBook(7));
    }

    // ---------- книги ----------

    @Test
    void getBookById_found_returnsBook() {
        Book book = book(1, 3, 3);
        when(bookRepository.findById(1)).thenReturn(Optional.of(book));

        assertSame(book, bookService.getById(1));
    }

    @Test
    void createBook_withCategory_setsCategory() {
        Category category = category(2, "Поезія");
        BookForm form = bookForm(3);
        form.setCategoryId(2);
        when(categoryRepository.findById(2)).thenReturn(Optional.of(category));
        when(bookRepository.save(any(Book.class))).then(returnsFirstArg());

        assertSame(category, bookService.create(form).getCategory());
    }

    @Test
    void createBook_unknownCategory_throws() {
        BookForm form = bookForm(3);
        form.setCategoryId(2);
        when(categoryRepository.findById(2)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> bookService.create(form));
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void updateBook_withAuthorAndCategory_setsBoth() {
        Author author = author(1, "Тарас", "Шевченко");
        Category category = category(2, "Поезія");
        BookForm form = bookForm(5);
        form.setAuthorId(1);
        form.setCategoryId(2);
        when(bookRepository.findById(1)).thenReturn(Optional.of(book(1, 5, 5)));
        when(authorRepository.findById(1)).thenReturn(Optional.of(author));
        when(categoryRepository.findById(2)).thenReturn(Optional.of(category));
        when(bookRepository.save(any(Book.class))).then(returnsFirstArg());

        Book saved = bookService.update(1, form);

        assertSame(author, saved.getAuthor());
        assertSame(category, saved.getCategory());
    }

    // ---------- автори ----------

    @Test
    void getAllAuthors_returnsRepositoryResult() {
        List<Author> authors = List.of(author(1, "Іван", "Франко"));
        when(authorRepository.findAll(any(Sort.class))).thenReturn(authors);

        assertEquals(authors, authorService.getAllAuthors());
    }

    @Test
    void getAuthorById_foundAndUnknown() {
        Author found = author(1, "Іван", "Франко");
        when(authorRepository.findById(1)).thenReturn(Optional.of(found));
        when(authorRepository.findById(2)).thenReturn(Optional.empty());

        assertSame(found, authorService.getById(1));
        assertThrows(BusinessException.class, () -> authorService.getById(2));
    }

    @Test
    void updateAuthor_nameTakenByAnotherAuthor_throws() {
        when(authorRepository.findById(1)).thenReturn(Optional.of(author(1, "Іван", "Франко")));
        when(authorRepository.findByFirstNameIgnoreCaseAndLastNameIgnoreCase("Леся", "Українка"))
                .thenReturn(Optional.of(author(2, "Леся", "Українка")));

        assertThrows(BusinessException.class, () -> authorService.update(1, author(null, "Леся", "Українка")));
        verify(authorRepository, never()).save(any(Author.class));
    }

    @Test
    void deleteAuthor_withoutBooks_deletes() {
        Author author = author(1, "Іван", "Франко");
        when(authorRepository.findById(1)).thenReturn(Optional.of(author));
        when(bookRepository.existsByAuthorAuthorId(1)).thenReturn(false);

        authorService.delete(1);

        verify(authorRepository).delete(author);
    }

    // ---------- категорії ----------

    @Test
    void getAllCategories_returnsRepositoryResult() {
        List<Category> categories = List.of(category(1, "Поезія"));
        when(categoryRepository.findAll(any(Sort.class))).thenReturn(categories);

        assertEquals(categories, categoryService.getAllCategories());
    }

    @Test
    void getCategoryById_foundAndUnknown() {
        Category found = category(1, "Поезія");
        when(categoryRepository.findById(1)).thenReturn(Optional.of(found));
        when(categoryRepository.findById(2)).thenReturn(Optional.empty());

        assertSame(found, categoryService.getById(1));
        assertThrows(BusinessException.class, () -> categoryService.getById(2));
    }

    @Test
    void updateCategory_success_changesName() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category(1, "Стара назва")));
        when(categoryRepository.findByCategoryNameIgnoreCase("Нова назва")).thenReturn(Optional.empty());
        when(categoryRepository.save(any(Category.class))).then(returnsFirstArg());

        assertEquals("Нова назва", categoryService.update(1, category(null, " Нова назва ")).getCategoryName());
    }

    @Test
    void updateCategory_nameTakenByAnotherCategory_throws() {
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category(1, "Поезія")));
        when(categoryRepository.findByCategoryNameIgnoreCase("Проза")).thenReturn(Optional.of(category(2, "Проза")));

        assertThrows(BusinessException.class, () -> categoryService.update(1, category(null, "Проза")));
        verify(categoryRepository, never()).save(any(Category.class));
    }

    @Test
    void deleteCategory_withoutBooks_deletes() {
        Category category = category(1, "Поезія");
        when(categoryRepository.findById(1)).thenReturn(Optional.of(category));
        when(bookRepository.existsByCategoryCategoryId(1)).thenReturn(false);

        categoryService.delete(1);

        verify(categoryRepository).delete(category);
    }
}
