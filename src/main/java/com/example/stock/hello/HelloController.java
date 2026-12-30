package com.example.stock.hello;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HelloController {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    @GetMapping("/hello")
    public String hello(@RequestParam(defaultValue = "bạn") String name) {
        return "Xin chào " + name;
    }

    @GetMapping("/time")
    public String time() {
        return LocalTime.now().format(TIME_FORMAT);
    }
}
