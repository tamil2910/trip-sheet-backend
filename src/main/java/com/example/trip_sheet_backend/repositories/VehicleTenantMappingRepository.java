package com.example.trip_sheet_backend.repositories;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.Vehicle;
import com.example.trip_sheet_backend.models.VehicleTenantMapping;

public interface VehicleTenantMappingRepository extends BaseRepository<VehicleTenantMapping, UUID> {

  boolean existsByVehicle_IdAndTenant_Id(UUID vehicleId, UUID tenantId);

  @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "tenant"})
  Optional<VehicleTenantMapping> findByVehicle_IdAndTenant_Id(UUID vehicleId, UUID tenantId);

  @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "tenant"})
  Optional<VehicleTenantMapping> findByTenant_IdAndVehicle_Id(UUID tenantId, UUID vehicleId);

  @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "tenant"})
  List<VehicleTenantMapping> findByTenant_Id(UUID tenantId);

  @Query("""
      select vehicle
      from VehicleTenantMapping mapping
      join mapping.vehicle vehicle
      left join fetch vehicle.vehicleType
      where mapping.tenant.id = :tenantId
        and mapping.active = true
        and mapping.isDeleted = false
        and vehicle.isDeleted = false
      order by vehicle.vehicleNumber, vehicle.id
      """)
  List<Vehicle> findActiveVehiclesByTenantId(@Param("tenantId") UUID tenantId);

  @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "tenant"})
  @Query("""
      SELECT mapping
      FROM VehicleTenantMapping mapping
      WHERE mapping.tenant.id = :tenantId
        AND NOT EXISTS (
          SELECT vehicleDriverMapping.id
          FROM VehicleDriverMapping vehicleDriverMapping
          WHERE vehicleDriverMapping.tenant.id = :tenantId
            AND vehicleDriverMapping.vehicle.id = mapping.vehicle.id
            AND vehicleDriverMapping.isActive = true
        )
      """)
  List<VehicleTenantMapping> findUnlinkedVehiclesByTenantId(@Param("tenantId") UUID tenantId);

  @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "tenant"})
  Optional<VehicleTenantMapping> findByTenant_IdAndVehicle_VehicleNumber(UUID tenantId, String vehicleNumber);

  @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "tenant"})
  Optional<VehicleTenantMapping> findByTenant_IdAndVehicle_ModelNameIgnoreCase(UUID tenantId, String modelName);
}
