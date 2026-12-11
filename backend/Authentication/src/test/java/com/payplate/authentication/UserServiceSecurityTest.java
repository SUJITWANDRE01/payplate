package com.payplate.authentication;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.payplate.authentication.Entity.Question;
import com.payplate.authentication.Entity.Role;
import com.payplate.authentication.Entity.User;
import com.payplate.authentication.dto.LoginResponseDto;
import com.payplate.authentication.dto.UserResponseDto;
import com.payplate.authentication.dto.VerifyAnswerResponseDto;
import com.payplate.authentication.repository.QuestionRepository;
import com.payplate.authentication.repository.RoleRepository;
import com.payplate.authentication.repository.UserRepository;
import com.payplate.authentication.security.JwtService;
import com.payplate.authentication.service.UserService;

@ExtendWith(MockitoExtension.class)
class UserServiceSecurityTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Spy
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Spy
    private JwtService jwtService = new JwtService(
            "test-jwt-secret-key-at-least-32-bytes-long",
            3600000L,
            600000L);

    @InjectMocks
    private UserService userService;

    private Role userRole;
    private Role waiterRole;
    private Question question;

    @BeforeEach
    void setUp() {
        userRole = new Role();
        userRole.setRoleid(2);
        userRole.setRolename("User");

        waiterRole = new Role();
        waiterRole.setRoleid(3);
        waiterRole.setRolename("Waiter");

        question = new Question();
        question.setQuestionid(1);
        question.setQuestion("What is your pet name?");
    }

    @Test
    void registerCustomerForcesUserRoleAndHashesPasswordAndAnswer() {
        Role attemptedAdmin = new Role();
        attemptedAdmin.setRoleid(1);

        User input = new User();
        input.setUsername("alice");
        input.setPassword("Alice@123");
        input.setMobileno("9999999999");
        input.setAnswer("Moti");
        input.setAddress("Pune");
        input.setRole(attemptedAdmin);
        input.setQuestion(question);

        when(roleRepository.findById(2)).thenReturn(Optional.of(userRole));
        when(questionRepository.findById(1)).thenReturn(Optional.of(question));
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(userRepository.existsByMobileno("9999999999")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setUserid(10);
            return u;
        });

        UserResponseDto result = userService.registerCustomer(input);

        assertEquals(2, result.getRole().getRoleid());
        assertEquals("User", result.getRole().getRolename());
        assertTrue(passwordEncoder.matches("Alice@123", input.getPassword()));
        assertTrue(passwordEncoder.matches("moti", input.getAnswer()));
    }

    @Test
    void registerStaffRejectsAdminRole() {
        Role adminRole = new Role();
        adminRole.setRoleid(1);

        User input = new User();
        input.setUsername("rogue");
        input.setPassword("Rogue@123");
        input.setRole(adminRole);

        assertThrows(IllegalArgumentException.class, () -> userService.registerStaff(input));
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginUpgradesLegacyPlaintextPasswordAndReturnsJwt() {
        User stored = new User();
        stored.setUserid(4);
        stored.setUsername("sujit");
        stored.setPassword("Sujit@123");
        stored.setRole(userRole);

        when(userRepository.findByUsername("sujit")).thenReturn(Optional.of(stored));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        LoginResponseDto response = userService.login("sujit", "Sujit@123");

        assertNotNull(response.getToken());
        assertEquals("sujit", jwtService.parseAuthToken(response.getToken()).getSubject());
        assertTrue(stored.getPassword().startsWith("$2"));
        assertTrue(passwordEncoder.matches("Sujit@123", stored.getPassword()));
    }

    @Test
    void verifyAnswerIssuesResetTokenAndUpdateRequiresIt() {
        User stored = new User();
        stored.setUserid(5);
        stored.setUsername("bob");
        stored.setPassword(passwordEncoder.encode("Old@123"));
        stored.setAnswer(passwordEncoder.encode("pune"));
        stored.setRole(waiterRole);

        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(stored));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        VerifyAnswerResponseDto verified = userService.verifyAnswer("bob", "Pune");
        assertTrue(verified.isVerified());
        assertNotNull(verified.getResetToken());

        assertThrows(SecurityException.class,
                () -> userService.updatePassword("bob", "New@123", "bad-token", null));

        boolean updated = userService.updatePassword("bob", "New@123", verified.getResetToken(), null);
        assertTrue(updated);
        assertTrue(passwordEncoder.matches("New@123", stored.getPassword()));
    }
}
