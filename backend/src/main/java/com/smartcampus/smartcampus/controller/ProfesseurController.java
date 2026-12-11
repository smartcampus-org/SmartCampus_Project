package com.smartcampus.smartcampus.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/professeur")
public class ProfesseurController {

    @GetMapping("/test")
    public String testProfesseurAccess() {
        return "Accès autorisé : PROFESSEUR";
    }
}
