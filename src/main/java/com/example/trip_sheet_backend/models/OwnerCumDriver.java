package com.example.trip_sheet_backend.models;

import com.example.trip_sheet_backend.common.models.BaseModel;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "owner_cum_drivers")
public class OwnerCumDriver extends BaseModel implements TenantScoped {
  @ManyToOne(optional = false)
  private Tenant tenant;

  @Column(nullable = false)
  private boolean active = true;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "converted_partner_id")
  private VendorPartner convertedPartner;

  private Long supplierLinkedAt;

  @OneToOne(optional = false)
  @JoinColumn(name = "driver_id", unique = true)
  private Driver driver;

  @OneToOne(optional = false)
  @JoinColumn(name = "vehicle_id", unique = true)
  private Vehicle vehicle;

  @Column(nullable = false, unique = true)
  private String licenceNumber;

  @Column(nullable = false, unique = true)
  private String registrationNumber;
}
