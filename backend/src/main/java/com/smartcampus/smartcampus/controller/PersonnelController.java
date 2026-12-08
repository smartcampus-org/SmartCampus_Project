package com.smartcampus.smartcampus.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/personnel")
public class PersonnelController {

    @GetMapping("/test")
    public String testPersonnelAccess() {
        return "Accès autorisé : PERSONNEL";
    }
}
