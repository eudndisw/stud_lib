package com.library.studentlibrary.service;

import com.library.studentlibrary.entity.Role;
import com.library.studentlibrary.entity.User;
import com.library.studentlibrary.repository.UserRepository;
import com.library.studentlibrary.service.impl.CustomUserDetailsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock private UserRepository userRepository;
    @InjectMocks private CustomUserDetailsService service;

    @Test
    void loadUser_returnsPasswordHashAndRole_andIgnoresEmailCase() {
        User user = new User();
        user.setEmail("student@library.com");
        user.setPasswordHash("BCRYPT_HASH");
        user.setRole(new Role("STUDENT"));
        when(userRepository.findByEmail("student@library.com")).thenReturn(Optional.of(user));

        UserDetails details = service.loadUserByUsername("  Student@Library.COM ");

        assertEquals("student@library.com", details.getUsername());
        assertEquals("BCRYPT_HASH", details.getPassword());
        assertTrue(details.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_STUDENT")));
    }

    @Test
    void loadUser_unknownEmail_throwsUsernameNotFound() {
        when(userRepository.findByEmail("nobody@library.com")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("nobody@library.com"));
    }
}
