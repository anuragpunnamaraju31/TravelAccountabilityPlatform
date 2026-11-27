package com.travelaccountability.backend.trip;

import com.travelaccountability.backend.budget.BudgetTier;
import com.travelaccountability.backend.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "trips")
public class Trip {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Column(name = "title", nullable = false, length = 200)
	private String title;

	@Column(name = "destination_name", nullable = false, length = 150)
	private String destinationName;

	@Column(name = "destination_country", length = 100)
	private String destinationCountry;

	@Column(name = "start_date", nullable = false)
	private LocalDate startDate;

	@Column(name = "end_date", nullable = false)
	private LocalDate endDate;

	@Column(name = "traveler_count", nullable = false)
	private int travelerCount;

	// @JdbcTypeCode(VARCHAR) keeps Hibernate from expecting a native MySQL ENUM column.
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "travel_mode", nullable = false, length = 50)
	private TravelMode travelMode;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "accommodation_tier", nullable = false, length = 50)
	private AccommodationTier accommodationTier;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "budget_tier", nullable = false, length = 30)
	private BudgetTier budgetTier;

	@Column(name = "total_budget_cap", precision = 12, scale = 2)
	private BigDecimal totalBudgetCap;

	@Column(name = "currency_code", nullable = false, length = 3)
	private String currencyCode = "INR";

	@Column(name = "destination_lat")
	private Double destinationLat;

	@Column(name = "destination_lng")
	private Double destinationLng;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 30)
	private TripStatus status;

	@JdbcTypeCode(SqlTypes.TIMESTAMP)
	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected Trip() {
	}

	public Trip(User user, String title, String destinationName, LocalDate startDate, LocalDate endDate,
			int travelerCount, TravelMode travelMode, AccommodationTier accommodationTier, BudgetTier budgetTier) {
		this.user = user;
		this.title = title;
		this.destinationName = destinationName;
		this.startDate = startDate;
		this.endDate = endDate;
		this.travelerCount = travelerCount;
		this.travelMode = travelMode;
		this.accommodationTier = accommodationTier;
		this.budgetTier = budgetTier;
		this.status = TripStatus.PLANNING;
	}

	@PrePersist
	void onCreate() {
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}

	public Long getId() { return id; }
	public User getUser() { return user; }
	public String getTitle() { return title; }
	public void setTitle(String title) { this.title = title; }
	public String getDestinationName() { return destinationName; }
	public String getDestinationCountry() { return destinationCountry; }
	public void setDestinationCountry(String country) { this.destinationCountry = country; }
	public LocalDate getStartDate() { return startDate; }
	public LocalDate getEndDate() { return endDate; }
	public int getTravelerCount() { return travelerCount; }
	public TravelMode getTravelMode() { return travelMode; }
	public AccommodationTier getAccommodationTier() { return accommodationTier; }
	public BudgetTier getBudgetTier() { return budgetTier; }
	public BigDecimal getTotalBudgetCap() { return totalBudgetCap; }
	public void setTotalBudgetCap(BigDecimal cap) { this.totalBudgetCap = cap; }
	public String getCurrencyCode() { return currencyCode; }
	public void setCurrencyCode(String currencyCode) { this.currencyCode = currencyCode; }
	public Double getDestinationLat() { return destinationLat; }
	public Double getDestinationLng() { return destinationLng; }
	public void setDestinationCoordinates(Double lat, Double lng) { this.destinationLat = lat; this.destinationLng = lng; }
	public TripStatus getStatus() { return status; }
	public void setStatus(TripStatus status) { this.status = status; }
	public Instant getCreatedAt() { return createdAt; }
}
