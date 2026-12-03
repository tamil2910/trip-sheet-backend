# Passenger (Guest Role) Module Implementation

This document outlines the requirements and API structure for the Passenger module, specifically for users with the **GUEST** role.

## 1. Backend Components

### Model
- **PassengerOrganisationTenantMapping**: Links the `UserAccount` (the Guest) to multiple `Tenant` (Organisations).

### Repository
- **PassengerOrganisationTenantMappingRepository**: Manages the `passenger_organisation_tenant_mappings` table.

### Service
- **PassengerService**: Interface defining the contract for passenger-related operations.
- **PassengerServiceImp**: Implementation of `PassengerService`, located in `services/PassengerService/`.
    - Implements logic for organization search and linking.
    - Implements logic for filtering and managing trips for `GUEST` users.

### Controller
- **PassengerController**: Located in `controllers/`. Handles all Guest-facing endpoints.

## 2. Organization Discovery & Linking

### Search Organisation
- **Endpoint**: `GET /passengers/organisation/search`
- **Param**: `uniqueCode` (String)
- **Description**: Allows a Guest to search for an organization using its unique code.
- **Response**: `Tenant`
```json
{
  "success": true,
  "message": "Organisation found",
  "data": {
    "id": "uuid",
    "tenantName": "ABC Travels",
    "contactEmail": "ops@abctravels.com",
    "tenantUniqueCode": "ABCT1234",
    "tenantType": "ORGANISATION",
    "isActive": true
  }
}
```

### Link Organisation
- **Endpoint**: `POST /passengers/organisation/link`
- **Body**: `{ "uniqueCode": "String" }`
- **Logic**:
    1. Validates the organization unique code.
    2. Creates a mapping in `passenger_organisation_tenant_mappings`.
    3. Updates the `UserAccount.tenant` to the newly linked organization.
- **Response**: success message only
```json
{
  "success": true,
  "message": "Organisation linked successfully",
  "data": null
}
```

### Guest Profile Organisations
- **Endpoint**: `GET /accounts/my-profile`
- For a `GUEST`, `user.organisations` lists active organisations linked through
  `passenger_organisation_tenant_mappings`.

### List Linked Passengers
- **Endpoint**: `GET /passengers/organisation/linked-passengers`
- **Access**: Organisation `ADMIN` accounts.
- The organisation is determined from the authenticated tenant; only active passenger links for that organisation are returned.
- Each item includes the guest account's `userId`, `username`, `email`, `phone`, `userActive`, and `linkedAt`.

### Unlink Passenger
- **Endpoint**: `DELETE /passengers/organisation/linked-passengers/{userId}`
- **Access**: Organisation `ADMIN` accounts.
- Deactivates only that organisation's passenger link; it does not deactivate the guest account.
- If the unlinked organisation was the guest's current tenant, the guest switches to their most recently linked active organisation, or has no tenant context if none remain.
- The guest can link again to reactivate the association.

## 3. Trip Management (Passenger Perspective)

Guests can only manage trips they are involved in.

### API Endpoints

### 3.1 Create Trip
- **Method**: `POST`
- **Endpoint**: `/passengers/trips`
- **Description**: Request a new trip for the guest's current organisation.
- **Rules**:
  - `isManualTrip` is forced to `false`
  - `organisationId` is ignored from payload and replaced by the linked guest organisation

**Request payload**
```json
{
  "tripType": "SINGLE",
  "parentTripId": null,
  "recurrenceInterval": null,
  "daysOfWeek": null,
  "recurrenceFrequency": null,
  "vendorId": null,
  "organisationId": null,
  "driverId": null,
  "vehicleId": null,
  "dutyTypeId": "uuid",
  "vehicleTypeId": "uuid",
  "passengerIds": ["uuid"],
  "bookerId": "uuid",
  "passengerCustomFieldValues": [],
  "pickupTime": 1718524800,
  "startDate": null,
  "endDate": null,
  "notes": "Airport pickup",
  "isManualTrip": false,
  "stops": [
    {
      "sequenceNumber": 1,
      "stopType": "PICKUP",
      "addressText": "Airport Terminal 1",
      "formattedAddress": "Airport Terminal 1",
      "latitude": 12.97,
      "longitude": 77.59,
      "accurate": true
    }
  ]
}
```

**Response payload**
```json
{
  "success": true,
  "message": "Trip request created",
  "data": {
    "id": "uuid",
    "tripCode": "12345678",
    "tripStatus": "CREATED",
    "tripType": "SINGLE"
  }
}
```

### 3.2 View/Search Trips
- **Method**: `GET`
- **Endpoint**: `/passengers/trips`
- **Description**: Lists trips where the guest is the booker or a passenger, within the currently linked organisation.
- **Common query params**:
  - `page`
  - `size`
  - `sort`
  - `searchValue`
  - `tripStatus`
  - `tripType`
  - `startDate`
  - `endDate`
  - `onlyCreated`

**Response payload**
```json
{
  "success": true,
  "message": "Trips fetched",
  "data": {
    "data": [],
    "currentPage": 0,
    "pageSize": 10,
    "currentPageCount": 0,
    "totalItems": 0,
    "totalPages": 0,
    "isFirst": true,
    "isLast": true,
    "hasNext": false,
    "hasPrevious": false,
    "page": 0,
    "size": 10
  }
}
```

### 3.3 Get Trip
- **Method**: `GET`
- **Endpoint**: `/passengers/trips/{id}`
- **Description**: Fetch details of a specific trip if the guest is involved in it.
- **Path param**: `id` (UUID)

**Response payload**
```json
{
  "success": true,
  "message": "Trip details fetched",
  "data": {
    "id": "uuid",
    "tripCode": "12345678",
    "tripStatus": "CREATED",
    "tripType": "SINGLE"
  }
}
```

### 3.4 Update Trip
- **Method**: `PUT`
- **Endpoint**: `/passengers/trips/{id}`
- **Description**: Updates a trip only when:
  - the trip is in `CREATED` status
  - the guest is the booker
- **Path param**: `id` (UUID)

**Request payload**
```json
{
  "tripType": "SINGLE",
  "organisationId": null,
  "vendorId": null,
  "driverId": null,
  "vehicleId": null,
  "dutyTypeId": "uuid",
  "vehicleTypeId": "uuid",
  "passengerIds": ["uuid"],
  "bookerId": "uuid",
  "passengerCustomFieldValues": [],
  "pickupTime": 1718524800,
  "startDate": null,
  "endDate": null,
  "notes": "Updated note",
  "isManualTrip": false,
  "stops": []
}
```

**Response payload**
```json
{
  "success": true,
  "message": "Trip updated successfully",
  "data": {
    "id": "uuid",
    "tripCode": "12345678",
    "tripStatus": "CREATED",
    "tripType": "SINGLE"
  }
}
```

### 3.5 Delete Trip
- **Method**: `DELETE`
- **Endpoint**: `/passengers/trips/{id}`
- **Description**: Cancels a trip only when it is in `CREATED` status.
- **Path param**: `id` (UUID)

**Response payload**
```json
{
  "success": true,
  "message": "Trip cancelled successfully",
  "data": null
}
```

## 4. Role & Permissions: GUEST

Endpoints are restricted to the `GUEST` role via Spring Security.

## 5. Implementation Notes

- **Security**: All endpoints must be secured with `@PreAuthorize("hasRole('GUEST')")`.
- **Isolation**: Guests can only see trips within the organization currently set in their `UserAccount`.
- **List response shape**: The trip list endpoint returns a paginated wrapper object with `data`, `currentPage`, `pageSize`, `currentPageCount`, `totalItems`, `totalPages`, `isFirst`, `isLast`, `hasNext`, `hasPrevious`, `page`, and `size`.
- **Mapping table**: `passenger_organisation_tenant_mappings` should keep one row per `(user_account_id, organisation_id)` pair.

## 6. Trip SOS

The trip backend provides two SOS trigger routes:

- `POST /trips/{tripId}/sos` for an authenticated passenger. The backend resolves the passenger using the user ID in the access token and verifies that passenger is assigned to the trip.
- `POST /trips/{tripId}/sos/guest` for a passenger opening their personal email link. The request must include the signed `token` from that link.

Both routes accept optional coordinates:

```json
{
  "token": "required only for the guest route",
  "latitude": 12.97,
  "longitude": 77.59
}
```

Coordinates may be omitted, but latitude and longitude must be supplied together. Each trigger is recorded in `trip_sos_events` with its passenger, server timestamp, source, and optional coordinates, and the trip status is changed to `SOS`. An individual email link is sent to each passenger with an email address when the trip is created. Configure its frontend base URL with `APP_TRIP_SOS_LINK_BASE` (default: `http://localhost:4200/sos`).

An authenticated passenger, vendor, or organisation user with trip-update access can resolve SOS alerts using `POST /trips/{tripId}/sos/resolve` and an optional body such as `{ "reason": "Passenger is safe" }`. A passenger using the email link can use `POST /trips/{tripId}/sos/resolve/guest` with `{ "token": "<personal SOS token>", "reason": "Passenger is safe" }`. A resolution closes all unresolved SOS events for the trip, records the resolver and time, and restores the trip's status from before the first active SOS.

## 7. Passenger Trip Feedback

When a passenger is dropped off and the trip becomes `COMPLETED`, the backend emails each passenger a link containing a unique signed feedback token. The token scopes submission to that passenger and trip. The existing `/feedback/submit?token=...` route accepts:

```json
{
  "overallExperienceRating": 5,
  "driverProfessionalismRating": 5,
  "vehicleCleanlinessRating": 4,
  "punctualityRating": 5,
  "recommendation": "YES",
  "suggestions": "Optional comments"
}
```

Ratings must be from 1 to 5; recommendation must be `YES`, `MAYBE`, or `NO`; suggestions are optional. A passenger can list their own submitted feedback using authenticated `GET /feedback/mine?page=0&size=10`. Vendor and organisation users with `CAN_READ_TRIP` can list feedback visible to their tenant using `GET /feedback?page=0&size=10`. Both list routes return paginated results and do not expose feedback outside the passenger or tenant scope.

---
*Created: 2026-06-16*
