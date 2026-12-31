package com.example.simple_spend.controller;

import com.example.simple_spend.model.Expense;
import com.example.simple_spend.model.ExpenseCategory;
import com.example.simple_spend.model.User;
import com.example.simple_spend.repository.ExpenseRepository;
import com.example.simple_spend.repository.UserRepository;
import com.example.simple_spend.service.AiService;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AiService aiService;

    private User getCurrentUser(Principal principal) {
        return userRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    @GetMapping
    public List<Expense> getExpenses(
            Principal principal,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {

        User user = getCurrentUser(principal);

        if (year != null && month != null) {
            YearMonth yearMonth = YearMonth.of(year, month);
            return expenseRepository.findByUserIdAndDateBetween(
                    user.getId(), yearMonth.atDay(1), yearMonth.atEndOfMonth());
        }

        return expenseRepository.findByUserId(user.getId());
    }

    @PostMapping
    public Expense createExpense(Principal principal, @RequestBody Expense expense) {
        User user = getCurrentUser(principal);
        expense.setUser(user);

        if (expense.getId() == null || expense.getId().isEmpty()) {
            expense.setId(UUID.randomUUID().toString());
        }
        return expenseRepository.save(expense);
    }

    @PostMapping("/ai")
    public ResponseEntity<?> createExpenseWithAi(Principal principal, @RequestBody String rawText) {
        User user = getCurrentUser(principal);

        String cleanText = rawText.trim();
        if (cleanText.startsWith("\"") && cleanText.endsWith("\"")) {
            cleanText = cleanText.substring(1, cleanText.length() - 1);
        }

        String parsedJsonString = aiService.parseExpenseWithAi(cleanText);

        try {
            JSONObject parsedJson = new JSONObject(parsedJsonString);
            Expense expense = new Expense();

            BigDecimal amountVal = BigDecimal.ZERO;
            if (parsedJson.has("amount")) {
                try {
                    amountVal = parsedJson.getBigDecimal("amount");
                } catch (Exception ex) {
                    try {
                        amountVal = BigDecimal.valueOf(parsedJson.getDouble("amount"));
                    } catch (Exception ignored) {}
                }
            }
            expense.setAmount(amountVal);

            String categoryStr = parsedJson.optString("category", "other").trim();
            ExpenseCategory matchedCategory = ExpenseCategory.other;
            for (ExpenseCategory cat : ExpenseCategory.values()) {
                if (cat.name().equalsIgnoreCase(categoryStr)) {
                    matchedCategory = cat;
                    break;
                }
            }
            expense.setCategory(matchedCategory);

            expense.setDescription(parsedJson.optString("description", cleanText));

            LocalDate parsedDate;
            try {
                parsedDate = LocalDate.parse(parsedJson.optString("date", LocalDate.now().toString()));
            } catch (Exception ex) {
                parsedDate = LocalDate.now();
            }
            expense.setDate(parsedDate);
            expense.setUser(user);

            if (expense.getId() == null || expense.getId().isEmpty()) {
                expense.setId(UUID.randomUUID().toString());
            }

            return ResponseEntity.ok(expenseRepository.save(expense));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Parsing error: " + e.getMessage());
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<Expense> updateExpense(
            Principal principal,
            @PathVariable String id,
            @RequestBody Expense expenseDetails) {

        User user = getCurrentUser(principal);

        return expenseRepository.findById(id)
                .map(expense -> {
                    if (!expense.getUser().getId().equals(user.getId())) {
                        return ResponseEntity.status(403).<Expense>build();
                    }
                    expense.setAmount(expenseDetails.getAmount());
                    expense.setCategory(expenseDetails.getCategory());
                    expense.setDate(expenseDetails.getDate());
                    expense.setDescription(expenseDetails.getDescription());
                    return ResponseEntity.ok(expenseRepository.save(expense));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteExpense(Principal principal, @PathVariable String id) {
        User user = getCurrentUser(principal);

        return expenseRepository.findById(id)
                .map(expense -> {
                    if (!expense.getUser().getId().equals(user.getId())) {
                        return ResponseEntity.status(403).<Void>build();
                    }
                    expenseRepository.delete(expense);
                    return ResponseEntity.noContent().<Void>build();
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
