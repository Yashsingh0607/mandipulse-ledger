package com.mandipulse.api;

import com.mandipulse.core.Calculator;
import com.mandipulse.core.Deal;
import com.mandipulse.core.DealParser;
import com.mandipulse.core.DealStore;
import com.mandipulse.core.Role;
import com.mandipulse.core.Totals;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class DealController {

    public record ParseRequest(String text) {
    }

    public record ConfirmRequest(Role role, int version) {
    }

    public record MismatchRequest(Role role, int version, BigDecimal expectedAmount) {
    }

    private final DealParser parser;
    private final Calculator calculator;
    private final DealStore store;

    public DealController(DealParser parser, Calculator calculator, DealStore store) {
        this.parser = parser;
        this.calculator = calculator;
        this.store = store;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    /** Text in, structured fields out. No totals here: the vendor reviews first. */
    @PostMapping("/parse")
    public Deal parse(@RequestBody ParseRequest request) {
        return parser.parse(request == null ? null : request.text());
    }

    /** Exact totals for reviewed fields, or a 400 listing what must be fixed. */
    @PostMapping("/calculate")
    public Totals calculate(@RequestBody Deal deal) {
        return calculator.calculate(deal);
    }

    /** "Theek hai": creates the deal as Version 1. */
    @PostMapping("/deals")
    public DealStore.DealView create(@RequestBody Deal deal) {
        return store.create(deal);
    }

    /** An edit: stores a new version and drops all earlier confirmations. */
    @PostMapping("/deals/{id}/versions")
    public DealStore.DealView newVersion(@PathVariable String id, @RequestBody Deal deal) {
        return store.newVersion(id, deal);
    }

    @PostMapping("/deals/{id}/confirm")
    public DealStore.DealView confirm(@PathVariable String id, @RequestBody ConfirmRequest request) {
        return store.confirm(id, request.version(), request.role());
    }

    @PostMapping("/deals/{id}/mismatch")
    public DealStore.DealView mismatch(@PathVariable String id, @RequestBody MismatchRequest request) {
        return store.mismatch(id, request.version(), request.role(), request.expectedAmount());
    }

    @GetMapping("/deals/{id}")
    public DealStore.DealView get(@PathVariable String id) {
        return store.get(id);
    }
}
