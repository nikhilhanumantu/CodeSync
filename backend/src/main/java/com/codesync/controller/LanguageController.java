package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.language.LanguageDefinition;
import com.codesync.language.LanguageRegistry;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;

@RestController
@RequestMapping("/api/languages")
public class LanguageController {

    private final LanguageRegistry languageRegistry;

    public LanguageController(LanguageRegistry languageRegistry) {
        this.languageRegistry = languageRegistry;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Collection<LanguageDefinition>>> listLanguages() {
        return ResponseEntity.ok(ApiResponse.success(languageRegistry.getAll()));
    }
}
