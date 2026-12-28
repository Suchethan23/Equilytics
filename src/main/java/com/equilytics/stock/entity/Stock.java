package com.equilytics.stock.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(
        name = "stocks",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_stocks_symbol_exchange",
                        columnNames = {"symbol", "exchange"}
                )
        }
)
public class Stock {

    public enum Exchange {
        NSE, BSE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
            nullable = false,
            length = 50,
            updatable = false
    )
    private String symbol;

    @Enumerated(EnumType.STRING)
    @Column(
            nullable = false,
            length = 20,
            updatable = false
    )
    private Exchange exchange;

    @Column(
            name = "company_name",
            nullable = false,
            length = 255
    )
    private String companyName;

    @Column(length = 12)
    private String isin;

    @Column(length = 100)
    private String sector;

    @Column(nullable = false)
    private boolean active;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(name = "symbol_token", length = 50)
    private String symbolToken;

    // Required by JPA
    protected Stock() {
    }

    public Stock(
            String symbol,
            String companyName,
            Exchange exchange,
            String isin,
            String sector) {

        this.symbol = symbol;
        this.companyName = companyName;
        this.exchange = exchange;
        this.isin = isin;
        this.sector = sector;
        this.active = true;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSymbol() {
        return symbol;
    }

    public Exchange getExchange() {
        return exchange;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getIsin() {
        return isin;
    }

    public void setIsin(String isin) {
        this.isin = isin;
    }

    public String getSector() {
        return sector;
    }

    public void setSector(String sector) {
        this.sector = sector;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getSymbolToken() {
        return symbolToken;
    }

    public void setSymbolToken(String symbolToken) {
        this.symbolToken = symbolToken;
    }

    @Override
    public boolean equals(Object o) {

        if (this == o) return true;

        if (!(o instanceof Stock other)) return false;

        return Objects.equals(symbol, other.symbol)
                && exchange == other.exchange;
    }

    @Override
    public int hashCode() {
        return Objects.hash(symbol, exchange);
    }

    @Override
    public String toString() {

        return "Stock{id=" + id +
                ", symbol=" + symbol +
                ", exchange=" + exchange +
                ", companyName=" + companyName +
                ", sector=" + sector +
                ", isin=" + isin +
                ", symbolToken=" + symbolToken +
                ", active=" + active + "}";
    }
}