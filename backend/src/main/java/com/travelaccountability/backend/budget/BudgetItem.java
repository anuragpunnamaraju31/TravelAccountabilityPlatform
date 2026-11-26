package com.travelaccountability.backend.budget;

import com.travelaccountability.backend.trip.Trip;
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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "budget_items")
public class BudgetItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "category", nullable = false, length = 50)
	private BudgetCategory category;

	@Column(name = "planned_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal plannedAmount;

	@Column(name = "actual_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal actualAmount = BigDecimal.ZERO.setScale(2);

	@Column(name = "notes", length = 255)
	private String notes;

	protected BudgetItem() {
	}

	public BudgetItem(Trip trip, BudgetCategory category, BigDecimal plannedAmount) {
		this.trip = trip;
		this.category = category;
		this.plannedAmount = plannedAmount;
	}

	public Long getId() { return id; }
	public Trip getTrip() { return trip; }
	public BudgetCategory getCategory() { return category; }
	public BigDecimal getPlannedAmount() { return plannedAmount; }
	public void setPlannedAmount(BigDecimal amount) { this.plannedAmount = amount; }
	public BigDecimal getActualAmount() { return actualAmount; }
	public void setActualAmount(BigDecimal amount) { this.actualAmount = amount; }
	public String getNotes() { return notes; }
	public void setNotes(String notes) { this.notes = notes; }
}
