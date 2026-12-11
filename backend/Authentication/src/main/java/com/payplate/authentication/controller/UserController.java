package com.payplate.authentication.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.payplate.authentication.Entity.Question;
import com.payplate.authentication.Entity.Role;
import com.payplate.authentication.Entity.User;
import com.payplate.authentication.dto.LoginResponseDto;
import com.payplate.authentication.dto.PasswordResetRequestDto;
import com.payplate.authentication.dto.UserResponseDto;
import com.payplate.authentication.dto.VerifyAnswerResponseDto;
import com.payplate.authentication.repository.QuestionRepository;
import com.payplate.authentication.repository.RoleRepository;
import com.payplate.authentication.service.UserService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/user")
public class UserController {

    @Autowired
    private UserService service;

    @Autowired
    private QuestionRepository questionRepo;

    @Autowired
    private RoleRepository roleRepo;

    // PUBLIC CUSTOMER REGISTER (role forced to User=2)
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody User user) {
        try {
            UserResponseDto created = service.registerCustomer(user);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // ADMIN-ONLY STAFF REGISTER (Cook / Waiter only)
    @PostMapping("/register-staff")
    public ResponseEntity<?> registerStaff(@RequestBody User user) {
        try {
            UserResponseDto created = service.registerStaff(user);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // LOGIN (returns JWT + sanitized user DTO)
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody User user) {
        try {
            LoginResponseDto logged = service.login(user.getUsername(), user.getPassword());
            return ResponseEntity.ok(logged);
        } catch (RuntimeException e) {
            if ("USER_NOT_FOUND".equals(e.getMessage())) {
                return ResponseEntity.status(404).body("User not found");
            }
            if ("WRONG_PASSWORD".equals(e.getMessage())) {
                return ResponseEntity.status(401).body("Wrong password");
            }
            return ResponseEntity.status(500).body("Something went wrong");
        }
    }

    // GET SECURITY QUESTION
    @GetMapping("/forgot/{username}")
    public ResponseEntity<?> forgot(@PathVariable String username) {
        String q = service.getQuestion(username);
        if (q == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(q);
    }

    // VERIFY SECURITY ANSWER (returns short-lived resetToken on success)
    @PostMapping("/verify")
    public ResponseEntity<VerifyAnswerResponseDto> verify(@RequestBody User user) {
        return ResponseEntity.ok(service.verifyAnswer(user.getUsername(), user.getAnswer()));
    }

    // UPDATE PASSWORD (requires valid resetToken or matching authenticated user)
    @PostMapping("/update")
    public ResponseEntity<?> update(
            @RequestBody PasswordResetRequestDto request,
            Authentication authentication) {
        try {
            String authUser = authentication != null ? authentication.getName() : null;
            boolean updated = service.updatePassword(
                    request.getUsername(),
                    request.getPassword(),
                    request.getResetToken(),
                    authUser);
            if (!updated) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User not found");
            }
            return ResponseEntity.ok(true);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid or expired password reset token");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // LOAD QUESTIONS FOR REGISTER
    @GetMapping("/questions")
    public List<Question> getQuestions() {
        return questionRepo.findAll();
    }

    // LOAD ROLES FOR STAFF REGISTER (Admin only)
    @GetMapping("/staff")
    public List<Role> getStaffRole() {
        return roleRepo.findByRoleidIn(List.of(3, 4));
    }

    // LOAD STAFF FOR ADMIN
    @GetMapping("/getstaff")
    public List<UserResponseDto> getStaff() {
        return service.getStaff();
    }

    // DELETE STAFF BY ADMIN
    @DeleteMapping("/deleteStaff/{id}")
    public ResponseEntity<?> deleteUser(@PathVariable int id) {
        try {
            service.deleteStaff(id);
            return ResponseEntity.ok("Deleted successfully");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        }
    }

    @GetMapping("/check-username")
    public ResponseEntity<Boolean> checkUsername(@RequestParam String username) {
        return ResponseEntity.ok(service.isUsernameExists(username));
    }

    @GetMapping("/getusername/{id}")
    public ResponseEntity<String> getUsername(@PathVariable int id) {
        return ResponseEntity.ok(service.getUsernameById(id));
    }

    @PostMapping("/logout")
    public ResponseEntity<String> logout(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ResponseEntity.ok("Logged out successfully");
    }

    @GetMapping("/currentuserprofile/{userid}")
    public ResponseEntity<?> getCurrentUser(
            @PathVariable int userid,
            Authentication authentication) {
        if (authentication == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        Integer tokenUserId = authentication.getDetails() instanceof Integer id ? id : null;
        if (!isAdmin && (tokenUserId == null || tokenUserId != userid)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Access denied");
        }

        UserResponseDto user = service.getUserProfile(userid);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok(user);
    }
}
