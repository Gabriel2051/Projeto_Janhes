package com.sualanchonete.api.controller;

import com.sualanchonete.api.service.FinanceService;
import com.sualanchonete.api.service.PdfService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/finance")
public class FinanceController {
    private final FinanceService financeService;
    private final PdfService pdfService;

    public FinanceController(FinanceService financeService, PdfService pdfService) {
        this.financeService = financeService;
        this.pdfService = pdfService;
    }

    @GetMapping("/dashboard")
    Map<String, Object> dashboard() {
        return financeService.dashboard();
    }

    @GetMapping("/cash-closing")
    Map<String, Object> cashClosing(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return financeService.cashClosing(start, end);
    }

    @GetMapping("/report")
    Map<String, Object> report(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return financeService.report(start, end);
    }

    @GetMapping("/report.pdf")
    ResponseEntity<byte[]> reportPdf(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=relatorio-lanchonete.pdf")
                .body(pdfService.financialReport(start, end));
    }
}
