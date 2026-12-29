package com.voiceagent.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "properties")
public class Property extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(name = "property_code", nullable = false, unique = true, length = 60)
    private String propertyCode;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "property_type", nullable = false, length = 20)
    private String propertyType; // 1BHK, 2BHK, 3BHK, VILLA, PLOT, PENTHOUSE

    @Column(nullable = false)
    private Integer bedrooms = 0;

    @Column(nullable = false)
    private Integer bathrooms = 0;

    @Column(name = "area_sqft", nullable = false)
    private Integer areaSqft;

    @Column(nullable = false, length = 150)
    private String location;

    @Column(nullable = false, length = 100)
    private String city = "Hyderabad";

    @Column(name = "price_inr", nullable = false, precision = 14, scale = 2)
    private BigDecimal priceInr;

    @Column(name = "price_display", nullable = false, length = 80)
    private String priceDisplay;

    @Enumerated(EnumType.STRING)
    @Column(name = "availability_status", nullable = false, length = 20)
    private Enums.AvailabilityStatus availabilityStatus = Enums.AvailabilityStatus.AVAILABLE;

    @Column(name = "units_available", nullable = false)
    private Integer unitsAvailable = 1;

    @Column(columnDefinition = "TEXT")
    private String amenities;

    @Column(columnDefinition = "TEXT")
    private String specifications;

    @Column(name = "rera_id", length = 80)
    private String reraId;

    @Column(name = "possession_date", length = 60)
    private String possessionDate;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public String getPropertyCode() { return propertyCode; }
    public void setPropertyCode(String propertyCode) { this.propertyCode = propertyCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getPropertyType() { return propertyType; }
    public void setPropertyType(String propertyType) { this.propertyType = propertyType; }
    public Integer getBedrooms() { return bedrooms; }
    public void setBedrooms(Integer bedrooms) { this.bedrooms = bedrooms; }
    public Integer getBathrooms() { return bathrooms; }
    public void setBathrooms(Integer bathrooms) { this.bathrooms = bathrooms; }
    public Integer getAreaSqft() { return areaSqft; }
    public void setAreaSqft(Integer areaSqft) { this.areaSqft = areaSqft; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public BigDecimal getPriceInr() { return priceInr; }
    public void setPriceInr(BigDecimal priceInr) { this.priceInr = priceInr; }
    public String getPriceDisplay() { return priceDisplay; }
    public void setPriceDisplay(String priceDisplay) { this.priceDisplay = priceDisplay; }
    public Enums.AvailabilityStatus getAvailabilityStatus() { return availabilityStatus; }
    public void setAvailabilityStatus(Enums.AvailabilityStatus availabilityStatus) { this.availabilityStatus = availabilityStatus; }
    public Integer getUnitsAvailable() { return unitsAvailable; }
    public void setUnitsAvailable(Integer unitsAvailable) { this.unitsAvailable = unitsAvailable; }
    public String getAmenities() { return amenities; }
    public void setAmenities(String amenities) { this.amenities = amenities; }
    public String getSpecifications() { return specifications; }
    public void setSpecifications(String specifications) { this.specifications = specifications; }
    public String getReraId() { return reraId; }
    public void setReraId(String reraId) { this.reraId = reraId; }
    public String getPossessionDate() { return possessionDate; }
    public void setPossessionDate(String possessionDate) { this.possessionDate = possessionDate; }
}

