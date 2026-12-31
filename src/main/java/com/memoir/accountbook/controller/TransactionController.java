package com.memoir.accountbook.controller;

import com.memoir.accountbook.dto.MonthlySummaryResponseDto;
import com.memoir.accountbook.dto.TransactionCreateRequestDto;
import com.memoir.accountbook.dto.TransactionResponseDto;
import com.memoir.accountbook.dto.TransactionUpdateRequestDto;
import com.memoir.accountbook.service.TransactionService;
import com.memoir.accountbook.util.SecurityUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;
    private final Path uploadDir;

    public TransactionController(TransactionService transactionService,
                                 @Value("${app.upload.dir:./uploads}") String uploadDir) {
        this.transactionService = transactionService;
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    // 이미지 파일 업로드 API
    @PostMapping("/upload")
    public ResponseEntity<String> uploadImage(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("파일이 없습니다.");
        }

        try {
            // 1. 저장할 파일명 생성 (UUID 활용)
            String originalFilename = file.getOriginalFilename();
            String extension = StringUtils.getFilenameExtension(originalFilename);
            String savedFilename = UUID.randomUUID().toString() + (extension != null ? "." + extension : "");

            // 2. 업로드 디렉터리를 만들고 파일 저장
            Files.createDirectories(uploadDir);
            File dest = uploadDir.resolve(savedFilename).toFile();
            file.transferTo(dest);

            // 3. 저장된 파일명 반환
            return ResponseEntity.ok(savedFilename);
        } catch (IOException e) {
            return ResponseEntity.status(500).body("파일 저장 중 오류 발생: " + e.getMessage());
        }
    }

    // 일별 거래 내역 조회
    @GetMapping("/daily")
    public ResponseEntity<List<TransactionResponseDto>> findMyDailyTransactions(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        String email = SecurityUtil.getCurrentUserEmail();
        List<TransactionResponseDto> transactions = transactionService.findMyDailyTransactions(email, date);
        return ResponseEntity.ok(transactions);
    }

    // 월별 거래 내역 조회
    @GetMapping("/monthly")
    public ResponseEntity<List<TransactionResponseDto>> findMyMonthlyTransactions(
            @RequestParam int year,
            @RequestParam int month) {
        String email = SecurityUtil.getCurrentUserEmail();
        List<TransactionResponseDto> transactions = transactionService.findMyMonthlyTransactions(email, year, month);
        return ResponseEntity.ok(transactions);
    }

    // 월별 요약 정보 (지출/수입 합계)
    @GetMapping("/summary/monthly")
    public ResponseEntity<MonthlySummaryResponseDto> getMonthlySummary(
            @RequestParam int year,
            @RequestParam int month) {
        String email = SecurityUtil.getCurrentUserEmail();
        MonthlySummaryResponseDto summary = transactionService.getMonthlySummary(email, year, month);
        return ResponseEntity.ok(summary);
    }

    // 새 거래 내역 및 일기 작성 (예외는 GlobalExceptionHandler가 처리)
    @PostMapping
    public ResponseEntity<Long> createTransaction(@RequestBody TransactionCreateRequestDto requestDto) {
        String email = SecurityUtil.getCurrentUserEmail();
        Long transactionId = transactionService.createTransaction(email, requestDto);
        return ResponseEntity.status(201).body(transactionId);
    }

    // 특정 거래 내역 상세 조회 (보안 강화: email 추가)
    @GetMapping("/{transactionId}")
    public ResponseEntity<TransactionResponseDto> findMyTransactionById(@PathVariable Long transactionId) {
        String email = SecurityUtil.getCurrentUserEmail();
        TransactionResponseDto transaction = transactionService.findMyTransactionById(email, transactionId);
        return ResponseEntity.ok(transaction);
    }

    // 거래 내역 및 일기 수정 (보안 강화: email 추가)
    @PutMapping("/{transactionId}")
    public ResponseEntity<Void> updateTransaction(
            @PathVariable Long transactionId,
            @RequestBody TransactionUpdateRequestDto requestDto) {
        String email = SecurityUtil.getCurrentUserEmail();
        transactionService.updateTransaction(email, transactionId, requestDto);
        return ResponseEntity.ok().build();
    }

    // 거래 내역 및 일기 삭제 (보안 강화: email 추가)
    @DeleteMapping("/{transactionId}")
    public ResponseEntity<Void> deleteTransaction(@PathVariable Long transactionId) {
        String email = SecurityUtil.getCurrentUserEmail();
        transactionService.deleteTransaction(email, transactionId);
        return ResponseEntity.ok().build();
    }

    // 거래 내역 및 일기 검색
    @GetMapping("/search")
    public ResponseEntity<List<TransactionResponseDto>> searchTransactions(@RequestParam String query) {
        String email = SecurityUtil.getCurrentUserEmail();
        List<TransactionResponseDto> results = transactionService.searchTransactions(email, query);
        return ResponseEntity.ok(results);
    }
}
