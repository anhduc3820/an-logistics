/* eslint-disable */
// Tự động sinh từ api/openapi.yaml bằng `pnpm gen:api` — không sửa tay.

export interface paths {
    "/api/v1/vehicles/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get"];
        put: operations["update"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/vehicles/{id}/documents/{docId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["updateDocument"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/vehicle-types/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_1"];
        put: operations["update_1"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/users/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_2"];
        put: operations["update_2"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list"];
        put: operations["update_3"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/roles/{id}/permissions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["permissions"];
        put: operations["updatePermissions"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/reason-codes/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["update_4"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/locations/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_3"];
        put: operations["update_5"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/drivers/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_4"];
        put: operations["update_6"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/drivers/{id}/leaves/{leaveId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["updateLeave"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/drivers/{id}/documents/{docId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["updateDocument_1"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/customers/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_5"];
        put: operations["update_7"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/customers/{id}/parties/{partyId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["updateParty"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/contracts/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_6"];
        put: operations["update_8"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/compliance-document-types/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["update_9"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/carriers/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_7"];
        put: operations["update_10"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/vehicles": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_1"];
        put?: never;
        post: operations["create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/vehicles/{id}/documents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listDocuments"];
        put?: never;
        post: operations["createDocument"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/vehicles/{id}/availability": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["updateAvailability"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/vehicle-types": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_2"];
        put?: never;
        post: operations["create_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/users": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_3"];
        put?: never;
        post: operations["create_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/users/{id}/sessions/{sessionId}/revoke": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["revokeSingleSession"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/users/{id}/revoke-sessions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["revokeSessions"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/users/{id}/reset-password": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resetPassword"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/roles/{id}/archive": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["archive"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/reason-codes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_4"];
        put?: never;
        post: operations["create_3"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/me/password": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["changePassword"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/locations": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_5"];
        put?: never;
        post: operations["create_4"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/drivers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_6"];
        put?: never;
        post: operations["create_5"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/drivers/{id}/leaves": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listLeaves"];
        put?: never;
        post: operations["createLeave"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/drivers/{id}/documents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listDocuments_1"];
        put?: never;
        post: operations["createDocument_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/driver/consents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["current"];
        put?: never;
        post: operations["record"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/customers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_7"];
        put?: never;
        post: operations["create_6"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/customers/{id}/parties": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listParties"];
        put?: never;
        post: operations["createParty"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/contracts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_8"];
        put?: never;
        post: operations["create_7"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/compliance-document-types": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_9"];
        put?: never;
        post: operations["create_8"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/carriers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_10"];
        put?: never;
        post: operations["create_9"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/carriers/{id}/vehicles": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addVehicle"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/carriers/{id}/drivers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addDriver"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/auth/logout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["logout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/auth/login": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["login"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/users/{id}/sessions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listSessions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/roles": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_11"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/me": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["me"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/geocode": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["search"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/audit-log": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["search_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        UpdateRequest: {
            /** Format: uuid */
            branchId?: string;
            plate: string;
            /** Format: uuid */
            vehicleTypeId: string;
            /** @enum {string} */
            ownership?: "OWNED" | "LEASED";
            payloadKg?: number;
            grossWeightKg?: number;
            /** Format: uuid */
            defaultDriverId?: string;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        VehicleDto: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            branchId?: string;
            plate?: string;
            plateNormalized?: string;
            kind?: string;
            /** Format: uuid */
            vehicleTypeId?: string;
            ownership?: string;
            payloadKg?: number;
            grossWeightKg?: number;
            /** Format: uuid */
            defaultDriverId?: string;
            availability?: string;
            availabilityNote?: string;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            updatedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        UpdateDocumentRequest: {
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            photoKeys?: string[];
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        ComplianceDocumentDto: {
            /** Format: uuid */
            id?: string;
            ownerType?: string;
            /** Format: uuid */
            ownerId?: string;
            docType?: string;
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            licenseClasses?: string[];
            licenseScheme?: string;
            photoKeys?: string[];
            /** Format: int32 */
            lastReminderDays?: number;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            updatedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        VehicleTypeView: {
            /** Format: uuid */
            id?: string;
            code?: string;
            name?: string;
            kind?: string;
            payloadKg?: number;
            grossWeightKg?: number;
            volumeM3?: number;
            /** Format: int32 */
            palletCapacity?: number;
            innerLengthM?: number;
            innerWidthM?: number;
            innerHeightM?: number;
            bodyType?: string;
            equipment?: string[];
            /** Format: date-time */
            archivedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        UpdateUserRequest: {
            phone: string;
            fullName: string;
            status: string;
            roleCodes?: string[];
            branchIds?: string[];
            /** Format: int64 */
            version: number;
        };
        UserView: {
            /** Format: uuid */
            id?: string;
            phone?: string;
            fullName?: string;
            status?: string;
            mustChangePassword?: boolean;
            roles?: string[];
            branchIds?: string[];
            /** Format: int64 */
            version?: number;
        };
        UpdateSettingsRequest: {
            values: {
                [key: string]: unknown;
            };
        };
        SettingItem: {
            key?: string;
            /** @enum {string} */
            type?: "INTEGER" | "BOOLEAN" | "STRING" | "ENUM" | "INTEGER_LIST" | "UUID_LIST";
            value?: unknown;
            defaultValue?: unknown;
            /** Format: int32 */
            min?: number;
            /** Format: int32 */
            max?: number;
            allowedValues?: string[];
            /** Format: int64 */
            version?: number;
        };
        UpdatePermissionsRequest: {
            permissions: string[];
            /** Format: int64 */
            version: number;
        };
        UpdateReasonCodeRequest: {
            label: string;
            requiresPhoto?: boolean;
            requiresNote?: boolean;
            /** Format: int32 */
            sortOrder?: number;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        ReasonCodeView: {
            /** Format: uuid */
            id?: string;
            groupCode?: string;
            code?: string;
            label?: string;
            requiresPhoto?: boolean;
            requiresNote?: boolean;
            /** Format: int32 */
            sortOrder?: number;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        LocationView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            partyId?: string;
            name?: string;
            addressText?: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            /** Format: int32 */
            geofenceRadiusM?: number;
            receivingHoursJson?: string;
            contactName?: string;
            contactPhone?: string;
            accessNote?: string;
            geocodeProvider?: string;
            /** Format: date-time */
            geocodedAt?: string;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        DriverDto: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            branchId?: string;
            /** Format: uuid */
            userId?: string;
            fullName?: string;
            phone?: string;
            userActive?: boolean;
            employeeCode?: string;
            status?: string;
            statusNote?: string;
            /** Format: uuid */
            defaultVehicleId?: string;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            updatedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        UpdateLeaveRequest: {
            /** Format: date */
            fromDate: string;
            /** Format: date */
            toDate: string;
            note?: string;
            /** Format: int64 */
            version: number;
        };
        DriverLeaveDto: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            driverId?: string;
            /** Format: date */
            fromDate?: string;
            /** Format: date */
            toDate?: string;
            note?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            updatedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        UpdateCustomerRequest: {
            code: string;
            name: string;
            taxCode?: string;
            contactName?: string;
            contactPhone?: string;
            contactEmail?: string;
            billingAddressText?: string;
            /** Format: int32 */
            pickupMinPhotos?: number;
            /** Format: int32 */
            deliveryMinPhotos?: number;
            signatureRequired?: boolean;
            documentPhotoRequired?: boolean;
            recipientNameRequired?: boolean;
            paperworkRequired?: boolean;
            paperworkReturnRequired?: boolean;
            noShare?: boolean;
            /** Format: int32 */
            photoRetentionMonths?: number;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CustomerView: {
            /** Format: uuid */
            id?: string;
            code?: string;
            name?: string;
            taxCode?: string;
            contactName?: string;
            contactPhone?: string;
            contactEmail?: string;
            billingAddressText?: string;
            /** Format: int32 */
            pickupMinPhotos?: number;
            /** Format: int32 */
            deliveryMinPhotos?: number;
            signatureRequired?: boolean;
            documentPhotoRequired?: boolean;
            recipientNameRequired?: boolean;
            paperworkRequired?: boolean;
            paperworkReturnRequired?: boolean;
            noShare?: boolean;
            /** Format: int32 */
            photoRetentionMonths?: number;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        UpdatePartyRequest: {
            code?: string;
            name: string;
            kind: string;
            contactName?: string;
            contactPhone?: string;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        PartyView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            customerId?: string;
            code?: string;
            name?: string;
            kind?: string;
            contactName?: string;
            contactPhone?: string;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        ContractView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            customerId?: string;
            code?: string;
            /** Format: date */
            validFrom?: string;
            /** Format: date */
            validTo?: string;
            periodType?: string;
            /** Format: int32 */
            periodAnchorDay?: number;
            assignmentRule?: string;
            statementTemplate?: string;
            fileKeys?: string[];
            notes?: string;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: int64 */
            version?: number;
            nextThreePeriods?: components["schemas"]["PeriodBounds"][];
        };
        PeriodBounds: {
            /** Format: date */
            start?: string;
            /** Format: date */
            end?: string;
        };
        ComplianceDocumentTypeDto: {
            /** Format: uuid */
            id?: string;
            code?: string;
            ownerType?: string;
            name?: string;
            hasExpiry?: boolean;
            blocksAssignment?: boolean;
            appliesToKinds?: string[];
            /** Format: date-time */
            archivedAt?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            updatedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        CarrierDriverView: {
            /** Format: uuid */
            id?: string;
            fullName?: string;
            phone?: string;
        };
        CarrierVehicleView: {
            /** Format: uuid */
            id?: string;
            plate?: string;
            plateNormalized?: string;
            /** Format: uuid */
            vehicleTypeId?: string;
        };
        CarrierView: {
            /** Format: uuid */
            id?: string;
            code?: string;
            name?: string;
            taxCode?: string;
            contactName?: string;
            contactPhone?: string;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: int64 */
            version?: number;
            vehicles?: components["schemas"]["CarrierVehicleView"][];
            drivers?: components["schemas"]["CarrierDriverView"][];
        };
        CreateRequest: {
            /** Format: uuid */
            branchId?: string;
            plate: string;
            /** Format: uuid */
            vehicleTypeId: string;
            /** @enum {string} */
            ownership?: "OWNED" | "LEASED";
            payloadKg?: number;
            grossWeightKg?: number;
            /** Format: uuid */
            defaultDriverId?: string;
        };
        CreateDocumentRequest: {
            docType: string;
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            photoKeys?: string[];
        };
        AvailabilityRequest: {
            /** @enum {string} */
            availability: "AVAILABLE" | "MAINTENANCE" | "SUSPENDED";
            note?: string;
            /** Format: int64 */
            version: number;
        };
        CreateUserRequest: {
            phone: string;
            fullName: string;
            password: string;
            roleCodes?: string[];
            branchIds?: string[];
        };
        ResetPasswordRequest: {
            newPassword: string;
        };
        ArchiveRoleRequest: {
            /** Format: int64 */
            version: number;
        };
        CreateReasonCodeRequest: {
            groupCode: string;
            code: string;
            label: string;
            requiresPhoto?: boolean;
            requiresNote?: boolean;
            /** Format: int32 */
            sortOrder?: number;
        };
        ChangePasswordRequest: {
            currentPassword: string;
            newPassword: string;
        };
        CreateLeaveRequest: {
            /** Format: date */
            fromDate: string;
            /** Format: date */
            toDate: string;
            note?: string;
        };
        ConsentRequest: {
            /** @enum {string} */
            action: "GRANT" | "WITHDRAW";
            policyVersion?: string;
            /** Format: uuid */
            deviceId?: string;
        };
        ConsentStatus: {
            consented?: boolean;
            currentPolicyVersion?: string;
            grantedPolicyVersion?: string;
            /** Format: date-time */
            grantedAt?: string;
            policySummary?: string;
        };
        CreateCustomerRequest: {
            code: string;
            name: string;
            taxCode?: string;
            contactName?: string;
            contactPhone?: string;
            contactEmail?: string;
            billingAddressText?: string;
            /** Format: int32 */
            pickupMinPhotos?: number;
            /** Format: int32 */
            deliveryMinPhotos?: number;
            signatureRequired?: boolean;
            documentPhotoRequired?: boolean;
            recipientNameRequired?: boolean;
            paperworkRequired?: boolean;
            paperworkReturnRequired?: boolean;
            noShare?: boolean;
            /** Format: int32 */
            photoRetentionMonths?: number;
        };
        CreatePartyRequest: {
            code?: string;
            name: string;
            kind: string;
            contactName?: string;
            contactPhone?: string;
        };
        AddVehicleRequest: {
            plate: string;
            /** Format: uuid */
            vehicleTypeId?: string;
        };
        AddDriverRequest: {
            fullName: string;
            phone?: string;
        };
        LoginRequest: {
            phone: string;
            password: string;
            /** @enum {string} */
            client?: "WEB" | "DRIVER_PWA";
            /** Format: uuid */
            deviceId?: string;
            deviceName?: string;
        };
        LoginResponse: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            companyId?: string;
            fullName?: string;
            phone?: string;
            mustChangePassword?: boolean;
            roles?: string[];
            permissions?: string[];
        };
        PageView: {
            items?: components["schemas"]["VehicleDto"][];
            /** Format: int64 */
            total?: number;
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
        };
        PageResultUserView: {
            items?: components["schemas"]["UserView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        SessionView: {
            id?: string;
            /** @enum {string} */
            client?: "WEB" | "DRIVER_PWA";
            /** Format: uuid */
            deviceId?: string;
            deviceName?: string;
            ip?: string;
            userAgent?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            lastSeenAt?: string;
            /** Format: date-time */
            revokedAt?: string;
        };
        RoleView: {
            /** Format: uuid */
            id?: string;
            code?: string;
            name?: string;
            isSystem?: boolean;
            /** Format: date-time */
            archivedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        RolePermissionsView: {
            /** Format: uuid */
            roleId?: string;
            code?: string;
            name?: string;
            permissions?: string[];
            /** Format: int64 */
            version?: number;
        };
        CurrentUser: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            companyId?: string;
            fullName?: string;
            phone?: string;
            mustChangePassword?: boolean;
            roles?: string[];
            permissions?: string[];
        };
        PageResultLocationView: {
            items?: components["schemas"]["LocationView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        CandidateView: {
            name?: string;
            addressText?: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            provider?: string;
        };
        PageResultCustomerView: {
            items?: components["schemas"]["CustomerView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        AuditEntry: {
            /** Format: int64 */
            id?: number;
            /** Format: date-time */
            occurredAt?: string;
            /** Format: uuid */
            actorUserId?: string;
            actorRoles?: string[];
            action?: string;
            entityType?: string;
            /** Format: uuid */
            entityId?: string;
            before?: unknown;
            after?: unknown;
            reasonCode?: string;
            reasonText?: string;
            requestId?: string;
        };
        PageResultAuditEntry: {
            items?: components["schemas"]["AuditEntry"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        CreateVehicleTypeRequest: {
            code: string;
            name: string;
            kind: string;
            payloadKg?: number;
            grossWeightKg?: number;
            volumeM3?: number;
            /** Format: int32 */
            palletCapacity?: number;
            innerLengthM?: number;
            innerWidthM?: number;
            innerHeightM?: number;
            bodyType?: string;
            equipment?: string[];
        };
        UpdateVehicleTypeRequest: {
            code: string;
            name: string;
            kind: string;
            payloadKg?: number;
            grossWeightKg?: number;
            volumeM3?: number;
            /** Format: int32 */
            palletCapacity?: number;
            innerLengthM?: number;
            innerWidthM?: number;
            innerHeightM?: number;
            bodyType?: string;
            equipment?: string[];
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CreateContractRequest: {
            /** Format: uuid */
            customerId: string;
            code: string;
            /** Format: date */
            validFrom: string;
            /** Format: date */
            validTo?: string;
            periodType: string;
            /** Format: int32 */
            periodAnchorDay?: number;
            assignmentRule: string;
            statementTemplate?: string;
            fileKeys?: string[];
            notes?: string;
        };
        UpdateContractRequest: {
            code: string;
            /** Format: date */
            validFrom: string;
            /** Format: date */
            validTo?: string;
            periodType: string;
            /** Format: int32 */
            periodAnchorDay?: number;
            assignmentRule: string;
            statementTemplate?: string;
            fileKeys?: string[];
            notes?: string;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CreateLocationRequest: {
            /** Format: uuid */
            partyId?: string;
            name: string;
            addressText: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            /** Format: int32 */
            geofenceRadiusM?: number;
            receivingHoursJson?: string;
            contactName?: string;
            contactPhone?: string;
            accessNote?: string;
            geocodeProvider?: string;
        };
        UpdateLocationRequest: {
            /** Format: uuid */
            partyId?: string;
            name: string;
            addressText: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            /** Format: int32 */
            geofenceRadiusM?: number;
            receivingHoursJson?: string;
            contactName?: string;
            contactPhone?: string;
            accessNote?: string;
            geocodeProvider?: string;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CreateCarrierRequest: {
            code: string;
            name: string;
            taxCode?: string;
            contactName?: string;
            contactPhone?: string;
        };
        UpdateCarrierRequest: {
            code: string;
            name: string;
            taxCode?: string;
            contactName?: string;
            contactPhone?: string;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CreateComplianceDocumentTypeRequest: {
            code: string;
            /** @enum {string} */
            ownerType: "VEHICLE" | "DRIVER";
            name: string;
            hasExpiry?: boolean;
            blocksAssignment?: boolean;
            appliesToKinds?: string[];
        };
        UpdateComplianceDocumentTypeRequest: {
            name: string;
            hasExpiry?: boolean;
            blocksAssignment?: boolean;
            appliesToKinds?: string[];
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CreateVehicleRequest: {
            /** Format: uuid */
            branchId?: string;
            plate: string;
            /** Format: uuid */
            vehicleTypeId: string;
            /** @enum {string} */
            ownership?: "OWNED" | "LEASED";
            payloadKg?: number;
            grossWeightKg?: number;
            /** Format: uuid */
            defaultDriverId?: string;
        };
        UpdateVehicleRequest: {
            /** Format: uuid */
            branchId?: string;
            plate: string;
            /** Format: uuid */
            vehicleTypeId: string;
            /** @enum {string} */
            ownership?: "OWNED" | "LEASED";
            payloadKg?: number;
            grossWeightKg?: number;
            /** Format: uuid */
            defaultDriverId?: string;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CreateVehicleDocumentRequest: {
            docType: string;
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            photoKeys?: string[];
        };
        UpdateVehicleDocumentRequest: {
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            photoKeys?: string[];
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        UpdateVehicleAvailabilityRequest: {
            /** @enum {string} */
            availability: "AVAILABLE" | "MAINTENANCE" | "SUSPENDED";
            note?: string;
            /** Format: int64 */
            version: number;
        };
        CreateDriverRequest: {
            /** Format: uuid */
            branchId?: string;
            /** Format: uuid */
            userId: string;
            employeeCode?: string;
            /** Format: uuid */
            defaultVehicleId?: string;
        };
        UpdateDriverRequest: {
            /** Format: uuid */
            branchId?: string;
            employeeCode?: string;
            /** @enum {string} */
            status?: "ACTIVE" | "SUSPENDED";
            statusNote?: string;
            /** Format: uuid */
            defaultVehicleId?: string;
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CreateDriverDocumentRequest: {
            docType: string;
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            licenseClasses?: string[];
            /** @enum {string} */
            licenseScheme?: "LEGACY_2017" | "LAW_2024";
            photoKeys?: string[];
        };
        UpdateDriverDocumentRequest: {
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            licenseClasses?: string[];
            /** @enum {string} */
            licenseScheme?: "LEGACY_2017" | "LAW_2024";
            photoKeys?: string[];
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        CreateDriverLeaveRequest: {
            /** Format: date */
            fromDate: string;
            /** Format: date */
            toDate: string;
            note?: string;
        };
        UpdateDriverLeaveRequest: {
            /** Format: date */
            fromDate: string;
            /** Format: date */
            toDate: string;
            note?: string;
            /** Format: int64 */
            version: number;
        };
        VehiclePageView: {
            items?: components["schemas"]["VehicleDto"][];
            /** Format: int64 */
            total?: number;
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
        };
        DriverPageView: {
            items?: components["schemas"]["DriverDto"][];
            /** Format: int64 */
            total?: number;
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
        };
    };
    responses: never;
    parameters: never;
    requestBodies: never;
    headers: never;
    pathItems: never;
}
export type $defs = Record<string, never>;
export interface operations {
    get: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehicleDto"];
                };
            };
        };
    };
    update: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateVehicleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehicleDto"];
                };
            };
        };
    };
    updateDocument: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
                docId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateVehicleDocumentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentDto"];
                };
            };
        };
    };
    get_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehicleTypeView"];
                };
            };
        };
    };
    update_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateVehicleTypeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehicleTypeView"];
                };
            };
        };
    };
    get_2: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserView"];
                };
            };
        };
    };
    update_2: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateUserRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserView"];
                };
            };
        };
    };
    list: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SettingItem"][];
                };
            };
        };
    };
    update_3: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateSettingsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SettingItem"][];
                };
            };
        };
    };
    permissions: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RolePermissionsView"];
                };
            };
        };
    };
    updatePermissions: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdatePermissionsRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    update_4: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateReasonCodeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReasonCodeView"];
                };
            };
        };
    };
    get_3: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["LocationView"];
                };
            };
        };
    };
    update_5: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateLocationRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["LocationView"];
                };
            };
        };
    };
    get_4: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DriverDto"];
                };
            };
        };
    };
    update_6: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateDriverRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DriverDto"];
                };
            };
        };
    };
    updateLeave: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
                leaveId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateDriverLeaveRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DriverLeaveDto"];
                };
            };
        };
    };
    updateDocument_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
                docId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateDriverDocumentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentDto"];
                };
            };
        };
    };
    get_5: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerView"];
                };
            };
        };
    };
    update_7: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateCustomerRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerView"];
                };
            };
        };
    };
    updateParty: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
                partyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdatePartyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PartyView"];
                };
            };
        };
    };
    get_6: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ContractView"];
                };
            };
        };
    };
    update_8: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateContractRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ContractView"];
                };
            };
        };
    };
    update_9: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateComplianceDocumentTypeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentTypeDto"];
                };
            };
        };
    };
    get_7: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CarrierView"];
                };
            };
        };
    };
    update_10: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateCarrierRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CarrierView"];
                };
            };
        };
    };
    list_1: {
        parameters: {
            query?: {
                q?: string;
                kind?: string;
                availability?: string;
                branchId?: string;
                includeArchived?: boolean;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehiclePageView"];
                };
            };
        };
    };
    create: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateVehicleRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehicleDto"];
                };
            };
        };
    };
    listDocuments: {
        parameters: {
            query?: {
                includeArchived?: boolean;
            };
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentDto"][];
                };
            };
        };
    };
    createDocument: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateVehicleDocumentRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentDto"];
                };
            };
        };
    };
    updateAvailability: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateVehicleAvailabilityRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehicleDto"];
                };
            };
        };
    };
    list_2: {
        parameters: {
            query?: {
                includeArchived?: boolean;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehicleTypeView"][];
                };
            };
        };
    };
    create_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateVehicleTypeRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["VehicleTypeView"];
                };
            };
        };
    };
    list_3: {
        parameters: {
            query?: {
                search?: string;
                status?: string;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PageResultUserView"];
                };
            };
        };
    };
    create_2: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateUserRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UserView"];
                };
            };
        };
    };
    revokeSingleSession: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
                sessionId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    revokeSessions: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": {
                        [key: string]: number;
                    };
                };
            };
        };
    };
    resetPassword: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ResetPasswordRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    archive: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ArchiveRoleRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    list_4: {
        parameters: {
            query?: {
                group?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReasonCodeView"][];
                };
            };
        };
    };
    create_3: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateReasonCodeRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReasonCodeView"];
                };
            };
        };
    };
    changePassword: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ChangePasswordRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    list_5: {
        parameters: {
            query?: {
                partyId?: string;
                search?: string;
                includeArchived?: boolean;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PageResultLocationView"];
                };
            };
        };
    };
    create_4: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateLocationRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["LocationView"];
                };
            };
        };
    };
    list_6: {
        parameters: {
            query?: {
                status?: string;
                branchId?: string;
                includeArchived?: boolean;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DriverPageView"];
                };
            };
        };
    };
    create_5: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateDriverRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DriverDto"];
                };
            };
        };
    };
    listLeaves: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DriverLeaveDto"][];
                };
            };
        };
    };
    createLeave: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateDriverLeaveRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DriverLeaveDto"];
                };
            };
        };
    };
    listDocuments_1: {
        parameters: {
            query?: {
                includeArchived?: boolean;
            };
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentDto"][];
                };
            };
        };
    };
    createDocument_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateDriverDocumentRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentDto"];
                };
            };
        };
    };
    current: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ConsentStatus"];
                };
            };
        };
    };
    record: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ConsentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ConsentStatus"];
                };
            };
        };
    };
    list_7: {
        parameters: {
            query?: {
                search?: string;
                includeArchived?: boolean;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PageResultCustomerView"];
                };
            };
        };
    };
    create_6: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateCustomerRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CustomerView"];
                };
            };
        };
    };
    listParties: {
        parameters: {
            query?: {
                includeArchived?: boolean;
            };
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PartyView"][];
                };
            };
        };
    };
    createParty: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreatePartyRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PartyView"];
                };
            };
        };
    };
    list_8: {
        parameters: {
            query?: {
                customerId?: string;
                includeArchived?: boolean;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ContractView"][];
                };
            };
        };
    };
    create_7: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateContractRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ContractView"];
                };
            };
        };
    };
    list_9: {
        parameters: {
            query?: {
                ownerType?: string;
                includeArchived?: boolean;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentTypeDto"][];
                };
            };
        };
    };
    create_8: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateComplianceDocumentTypeRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ComplianceDocumentTypeDto"];
                };
            };
        };
    };
    list_10: {
        parameters: {
            query?: {
                includeArchived?: boolean;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CarrierView"][];
                };
            };
        };
    };
    create_9: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateCarrierRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CarrierView"];
                };
            };
        };
    };
    addVehicle: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AddVehicleRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CarrierVehicleView"];
                };
            };
        };
    };
    addDriver: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AddDriverRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CarrierDriverView"];
                };
            };
        };
    };
    logout: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    login: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["LoginRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["LoginResponse"];
                };
            };
        };
    };
    listSessions: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["SessionView"][];
                };
            };
        };
    };
    list_11: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RoleView"][];
                };
            };
        };
    };
    me: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CurrentUser"];
                };
            };
        };
    };
    search: {
        parameters: {
            query?: {
                q?: string;
                nearLat?: number;
                nearLng?: number;
                sessionToken?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CandidateView"][];
                };
            };
        };
    };
    search_1: {
        parameters: {
            query?: {
                entityType?: string;
                entityId?: string;
                actorUserId?: string;
                from?: string;
                to?: string;
                page?: number;
                size?: number;
                sort?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PageResultAuditEntry"];
                };
            };
        };
    };
}
