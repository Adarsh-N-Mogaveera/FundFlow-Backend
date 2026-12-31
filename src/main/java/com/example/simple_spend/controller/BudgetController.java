package com.example.simple_spend.controller;

import com.example.simple_spend.model.Budget;
import com.example.simple_spend.model.ExpenseCategory;
import com.example.simple_spend.model.User;
import com.example.simple_spend.repository.BudgetRepository;
import com.example.simple_spend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {

    @Autowired
    private BudgetRepository budgetRepository;

    @Autowired
    private UserRepository userRepository;

    private User getCurrentUser(Principal principal) {
        return userRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    @GetMapping
    public List<Budget> getAllBudgets(Principal principal) {
        User user = getCurrentUser(principal);
        return budgetRepository.findByUserId(user.getId());
    }

    @PutMapping("/{category}")
    public Budget setBudget(
            Principal principal,
            @PathVariable ExpenseCategory category,
            @RequestBody Budget budgetDetails) {

        User user = getCurrentUser(principal);

        Budget budget = budgetRepository.findByUserIdAndCategory(user.getId(), category)
                .orElseGet(() -> {
                    Budget newBudget = new Budget();
                    newBudget.setCategory(category);
                    newBudget.setUser(user);
                    return newBudget;
                });

        budget.setLimit(budgetDetails.getLimit());
        return budgetRepository.save(budget);
    }
}
