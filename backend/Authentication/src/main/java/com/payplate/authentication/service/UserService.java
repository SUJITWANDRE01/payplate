package com.payplate.authentication.service;

import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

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

@Service
public class UserService {

    private static final int ROLE_USER_ID = 2;
    private static final List<Integer> STAFF_ROLE_IDS = List.of(3, 4);

    @Autowired
    private UserRepository repo;

    @Autowired
    private RoleRepository roleRepo;

    @Autowired
    private QuestionRepository questionRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    public UserResponseDto registerCustomer(User user) {
        Role customerRole = roleRepo.findById(ROLE_USER_ID)
                .orElseThrow(() -> new IllegalStateException("Customer role not configured"));
        user.setRole(customerRole);
        return saveNewUser(user);
    }

    public UserResponseDto registerStaff(User user) {
        Integer requestedRoleId = user.getRole() != null ? user.getRole().getRoleid() : null;
        if (requestedRoleId == null || !STAFF_ROLE_IDS.contains(requestedRoleId)) {
            throw new IllegalArgumentException("Staff role must be Waiter (3) or Cook (4)");
        }
        Role staffRole = roleRepo.findById(requestedRoleId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid staff role"));
        user.setRole(staffRole);
        return saveNewUser(user);
    }

    private UserResponseDto saveNewUser(User user) {
        if (user.getUsername() == null || user.getUsername().isBlank()) {
            throw new IllegalArgumentException("Username is required");
        }
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new IllegalArgumentException("Password is required");
        }
        if (repo.existsByUsername(user.getUsername().trim())) {
            throw new IllegalStateException("USERNAME_EXISTS");
        }
        if (user.getMobileno() != null && !user.getMobileno().isBlank()
                && repo.existsByMobileno(user.getMobileno().trim())) {
            throw new IllegalStateException("MOBILE_EXISTS");
        }

        if (user.getQuestion() != null && user.getQuestion().getQuestionid() != null) {
            Question q = questionRepo.findById(user.getQuestion().getQuestionid())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid security question"));
            user.setQuestion(q);
        }

        user.setUsername(user.getUsername().trim());
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        if (user.getAnswer() != null) {
            user.setAnswer(passwordEncoder.encode(normalizeAnswer(user.getAnswer())));
        }

        User saved = repo.save(user);
        return UserResponseDto.from(saved);
    }

    public LoginResponseDto login(String username, String rawPassword) {
        User user = repo.findByUsername(username).orElse(null);

        if (user == null) {
            throw new RuntimeException("USER_NOT_FOUND");
        }

        if (!matchesWithLegacyUpgrade(rawPassword, user.getPassword(), upgraded -> {
            user.setPassword(upgraded);
            repo.save(user);
        })) {
            throw new RuntimeException("WRONG_PASSWORD");
        }

        String token = jwtService.generateAuthToken(user);
        return new LoginResponseDto(token, UserResponseDto.from(user));
    }

    public String getQuestion(String username) {
        User user = repo.findByUsername(username).orElse(null);
        if (user == null || user.getQuestion() == null) return null;
        return user.getQuestion().getQuestion();
    }

    public VerifyAnswerResponseDto verifyAnswer(String username, String rawAnswer) {
        User user = repo.findByUsername(username).orElse(null);
        if (user == null || rawAnswer == null || user.getAnswer() == null) {
            return new VerifyAnswerResponseDto(false, null);
        }

        String normalized = normalizeAnswer(rawAnswer);
        boolean matched;
        if (isBcryptHash(user.getAnswer())) {
            matched = passwordEncoder.matches(normalized, user.getAnswer());
        } else {
            // Transparently migrate legacy plaintext security answers on verification
            matched = user.getAnswer().trim().equalsIgnoreCase(rawAnswer.trim());
            if (matched) {
                user.setAnswer(passwordEncoder.encode(normalized));
                repo.save(user);
            }
        }

        if (!matched) {
            return new VerifyAnswerResponseDto(false, null);
        }
        return new VerifyAnswerResponseDto(true, jwtService.generateResetToken(user.getUsername()));
    }

    public boolean updatePassword(String username, String newPassword, String resetToken, String authenticatedUsername) {
        boolean authorizedByResetToken = jwtService.validateResetToken(resetToken, username);
        boolean authorizedBySessionUser = authenticatedUsername != null && authenticatedUsername.equals(username);

        if (!authorizedByResetToken && !authorizedBySessionUser) {
            throw new SecurityException("INVALID_RESET_TOKEN");
        }
        if (newPassword == null || newPassword.isBlank()) {
            throw new IllegalArgumentException("Password is required");
        }

        User user = repo.findByUsername(username).orElse(null);
        if (user == null) return false;
        user.setPassword(passwordEncoder.encode(newPassword));
        repo.save(user);
        return true;
    }

    public List<UserResponseDto> getStaff() {
        return repo.findByRole_RoleidIn(STAFF_ROLE_IDS)
                .stream()
                .map(UserResponseDto::from)
                .toList();
    }

    public void deleteStaff(int id) {
        User user = repo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Staff user not found"));
        Integer roleId = user.getRole() != null ? user.getRole().getRoleid() : null;
        if (roleId == null || !STAFF_ROLE_IDS.contains(roleId)) {
            throw new IllegalArgumentException("Cannot delete non-staff user");
        }
        repo.deleteById(id);
    }

    public boolean isUsernameExists(String username) {
        return repo.existsByUsername(username);
    }

    public String getUsernameById(int id) {
        return repo.findUsernameById(id)
                .orElse("Unknown User");
    }

    public UserResponseDto getUserProfile(int userid) {
        return repo.findById(userid)
                .map(UserResponseDto::from)
                .orElse(null);
    }

    private boolean matchesWithLegacyUpgrade(
            String rawValue,
            String storedValue,
            java.util.function.Consumer<String> onUpgrade) {
        if (rawValue == null || storedValue == null) {
            return false;
        }
        if (isBcryptHash(storedValue)) {
            return passwordEncoder.matches(rawValue, storedValue);
        }
        // Legacy plaintext migration path
        if (storedValue.equals(rawValue)) {
            onUpgrade.accept(passwordEncoder.encode(rawValue));
            return true;
        }
        return false;
    }

    private static boolean isBcryptHash(String value) {
        return value.startsWith("$2a$") || value.startsWith("$2b$") || value.startsWith("$2y$");
    }

    private static String normalizeAnswer(String answer) {
        return answer.trim().toLowerCase(Locale.ROOT);
    }
}
