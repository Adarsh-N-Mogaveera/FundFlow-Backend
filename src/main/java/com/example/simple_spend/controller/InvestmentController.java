package com.example.simple_spend.controller;

import com.example.simple_spend.model.Investment;
import com.example.simple_spend.model.User;
import com.example.simple_spend.repository.InvestmentRepository;
import com.example.simple_spend.repository.UserRepository;
import com.example.simple_spend.service.MarketDataService;
import com.example.simple_spend.service.MarketDataService.AssetMarketDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/investments")
public class InvestmentController {

    @Autowired
    private InvestmentRepository investmentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MarketDataService marketDataService;

    private User getCurrentUser(Principal principal) {
        return userRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new RuntimeException("User session profile not found"));
    }

    @GetMapping
    public List<Investment> getUserInvestments(Principal principal) {
        User user = getCurrentUser(principal);
        List<Investment> holdings = investmentRepository.findByUserId(user.getId());

        // Automatically refresh current live market prices (uses 30-min cache in MarketDataService)
        for (Investment h : holdings) {
            try {
                AssetMarketDTO quote = marketDataService.getMarketQuote(h.getSymbol());
                if (quote != null && quote.currentPrice > 0) {
                    BigDecimal latestPrice = BigDecimal.valueOf(quote.currentPrice);
                    if (h.getCurrentPrice() == null || h.getCurrentPrice().compareTo(latestPrice) != 0) {
                        h.setCurrentPrice(latestPrice);
                        investmentRepository.save(h);
                    }
                }
            } catch (Exception ignored) {
                // Keep existing cached price if network call fails
            }
        }

        return holdings;
    }

    @PostMapping
    public Investment createInvestment(Principal principal, @RequestBody Investment investment) {
        User user = getCurrentUser(principal);
        investment.setUser(user);

        if (investment.getId() == null || investment.getId().isEmpty()) {
            investment.setId("inv-" + UUID.randomUUID().toString());
        }

        // Look up live current price if missing
        if (investment.getCurrentPrice() == null) {
            AssetMarketDTO quote = marketDataService.getMarketQuote(investment.getSymbol());
            if (quote != null && quote.currentPrice > 0) {
                investment.setCurrentPrice(BigDecimal.valueOf(quote.currentPrice));
            } else {
                investment.setCurrentPrice(investment.getAvgBuyPrice());
            }
        }

        return investmentRepository.save(investment);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Investment> updateInvestment(
            Principal principal,
            @PathVariable String id,
            @RequestBody Investment details) {

        User user = getCurrentUser(principal);

        return investmentRepository.findById(id)
                .map(holding -> {
                    if (!holding.getUser().getId().equals(user.getId())) {
                        return ResponseEntity.status(403).<Investment>build();
                    }
                    holding.setQuantity(details.getQuantity());
                    holding.setAvgBuyPrice(details.getAvgBuyPrice());
                    if (details.getCurrentPrice() != null) {
                        holding.setCurrentPrice(details.getCurrentPrice());
                    }
                    return ResponseEntity.ok(investmentRepository.save(holding));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteInvestment(Principal principal, @PathVariable String id) {
        User user = getCurrentUser(principal);

        return investmentRepository.findById(id)
                .map(holding -> {
                    if (!holding.getUser().getId().equals(user.getId())) {
                        return ResponseEntity.status(403).<Void>build();
                    }
                    investmentRepository.delete(holding);
                    return ResponseEntity.noContent().<Void>build();
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
