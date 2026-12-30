package com.example.stock.user;

import com.example.stock.user.dto.UserResponse;
import com.example.stock.user.exception.UserNotFoundException;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository repository;

    public UserController(UserRepository repository) {
        this.repository = repository;
    }

    // GET /api/users/an → {"username":"an","balance":100000000}
    // (API chỉ đọc 1 dòng, không có logic nghiệp vụ nên gọi thẳng repository cho gọn)
    @GetMapping("/{username}")
    @Transactional(readOnly = true)
    public UserResponse findOne(@PathVariable String username) {
        return repository.findByUsername(username)
            .map(UserResponse::from)
            .orElseThrow(() -> new UserNotFoundException(username));
    }
}
