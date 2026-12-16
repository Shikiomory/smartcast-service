package com.sbertech.app.controller;

import com.sbertech.app.search.CatalogSearchService;
import com.sbertech.core.dto.CatalogSearchPage;
import com.sbertech.core.dto.CatalogSearchPage.Type;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
@RequestMapping("/rest-api/public/search")
@RequiredArgsConstructor
public class CatalogSearchController {
    private final CatalogSearchService searchService;

    @GetMapping
    public CatalogSearchPage search(@RequestParam String q,
                                    @RequestParam(required = false) Type type,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return searchService.search(q, type, page, size);
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ProblemDetail invalidParameters() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Проверьте параметры q, type, page и size");
    }
}
