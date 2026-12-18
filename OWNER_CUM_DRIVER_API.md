# Owner-cum-driver API

All routes require an authenticated vendor. Use the ownership UUID returned as `data.ownerCumDriverId` from creation for `{id}`. The API returns `success`, `message` and `data`. Reads and changes are scoped to the vendor in the token.

| Method | Path | Result in data |
| --- | --- | --- |
| POST | `/owner-cum-drivers/add` | Created driver, vehicle, ownership, assignment and default package IDs |
| GET | `/owner-cum-drivers?page=0&size=20&active=true&search=Ram` | Page with summary rows in `content` |
| GET | `/owner-cum-drivers/{id}` | IDs, active flag, driverInfo, vehicleInfo and rateCardPackage |
| PUT | `/owner-cum-drivers/{id}` | Updated details |
| PATCH | `/owner-cum-drivers/{id}/status` | Updated summary |
| GET | `/owner-cum-drivers/{id}/rate-cards` | Default package with id, name, validFrom and rateCardItems |
| PUT | `/owner-cum-drivers/{id}/rate-cards` | Updated default package |
| DELETE | `/owner-cum-drivers/{id}` | Null after archival |
| POST | `/owner-cum-drivers/{id}/convert-to-vendor-partner` | ownerCumDriverId, vendorPartnerId, partnerVendorId, contractStatus and isOwnerCumDriver |

List parameters are optional. Search matches driver name, phone or normalized registration. Omit `active` for both active and inactive records. Archived records are excluded.

## Create or edit

Use real vehicle type and duty type UUIDs. Creation requires at least one rate. PUT requires both driverInfo and vehicleInfo. Omit rateCardItems on PUT to retain the current prices. The package name follows the driver's full name and registration.

```json
{
  "driverInfo": {
    "fullName": "Ramesh Kumar",
    "phoneNumber": "9876543210",
    "email": "ramesh@example.com",
    "licenceNumber": "DL123456",
    "licenceExpiry": "2030-12-31",
    "bloodGroup": "B+"
  },
  "vehicleInfo": {
    "registrationNumber": "KA01AB1234",
    "model": "Toyota Etios",
    "vehicleTypeId": "c795a440-c92f-481c-991d-8e24624c139a",
    "fuelType": "DIESEL",
    "colour": "White"
  },
  "rateCardItems": [
    {
      "dutyTypeId": "9a8f35ae-9d35-417b-90cb-ea11f673bd72",
      "baseFare": 1800,
      "extraKmCharges": 14,
      "extraHrCharges": 150
    }
  ]
}
```

## Replace rates

Send the complete desired list to PUT `/{id}/rate-cards`. Omitted duties are removed. Amounts are nonnegative, with at most two decimal places. Duty IDs must be distinct. Existing PO amounts are preserved. Trip completion uses the matching duty rate available at billing time.

```json
{
  "rateCardItems": [
    {
      "dutyTypeId": "9a8f35ae-9d35-417b-90cb-ea11f673bd72",
      "baseFare": 1900,
      "extraKmCharges": 15,
      "extraHrCharges": 160
    }
  ]
}
```

## Status and deletion

Send `{"active":false}` to suspend or `{"active":true}` to restore the vendor's driver, vehicle and assignment mappings. DELETE archives the ownership permanently and preserves identifiers and financial references. Use status for temporary suspension. Open trips block deactivation, deletion, conversion and changes to licence, registration or vehicle type.

## Convert to supplier

Use an existing active supplier tenant UUID, or onboard the supplier first through `POST /tenants/create_partner_tenant`. The conversion creates a partner relationship or reuses an active one without existing pricing or contract status. Supply contract boundaries in Unix milliseconds.

```json
{
  "partnerVendorId": "a8857399-0563-4c2a-a642-02a1464f7b27",
  "city": "Chennai",
  "validFrom": 1798761600000,
  "validTo": 1830297599999,
  "paymentTimelineInDays": 30
}
```

Conversion immediately archives the owner record and creates supplier driver and vehicle entries. Copied rates enter `PENDING_APPROVAL`. Use the existing partner rate review process under `/vendor-partner-rate-cards`. When the contract becomes active through review, the supplier gains a driver membership and a vehicle record under its tenant. Rejection leaves the owner archived. Historical trips, POs and invoices keep their original references.

## Deployment and permissions

Spring runs `sql/owner-cum-driver.sql` after `sql/schema.sql` and before Hibernate validation. On the first startup the database user needs permission to create and alter tables. Existing driver memberships default to `is_owner_cum_driver = false`. The script skips previously applied changes. Do not rerun the three one-time 20261218 migration files after automatic initialization.

The endpoints use `CAN_CREATE_VEHICLEDRIVERMAPPING`, `CAN_READ_VEHICLEDRIVERMAPPING`, `CAN_UPDATE_VEHICLEDRIVERMAPPING` and `CAN_DELETE_VEHICLEDRIVERMAPPING` for their corresponding operations. Conversion requires update access and `CAN_CREATE_TENANT`.
