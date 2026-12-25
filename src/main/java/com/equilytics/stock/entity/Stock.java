package com.equilytics.stock.entity;

import java.time.Instant;
import java.util.Objects;

public class Stock {

    public enum Exchange { NSE, BSE }

    private Long id;                 // null until the repository saves it
    private final String symbol;     // identity: never changes
    private final Exchange exchange; // identity: never changes
    private String companyName;
    private String isin;
    private String sector;
    private boolean active;
    private final Instant createdAt;

    private String symbolToken;   // Angel One token, e.g. "2885"; can change, so not final



    public Stock(String symbol, String companyName, Exchange exchange,
                 String isin, String sector) {
        this.symbol = symbol;
        this.companyName = companyName;
        this.exchange = exchange;
        this.isin = isin;
        this.sector = sector;
        this.active = true;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSymbol() { return symbol; }
    public Exchange getExchange() { return exchange; }
    public Instant getCreatedAt() { return createdAt; }

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }

    public String getIsin() { return isin; }
    public void setIsin(String isin) { this.isin = isin; }

    public String getSector() { return sector; }
    public void setSector(String sector) { this.sector = sector; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public String getSymbolToken() { return symbolToken; }
    public void setSymbolToken(String symbolToken) { this.symbolToken = symbolToken; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Stock other)) return false;
        return Objects.equals(symbol, other.symbol) && exchange == other.exchange;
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