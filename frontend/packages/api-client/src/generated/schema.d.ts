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
    "/api/v1/trips/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_3"];
        put: operations["update_3"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tracking/device-mappings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list"];
        put: operations["replace"];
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
        get: operations["list_1"];
        put: operations["update_4"];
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
    "/api/v1/recurring-orders/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_4"];
        put: operations["update_5"];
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
        put: operations["update_6"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/orders/{id}": {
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
    "/api/v1/locations/{id}": {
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
    "/api/v1/drivers/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_7"];
        put: operations["update_9"];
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
        get: operations["get_8"];
        put: operations["update_10"];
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
    "/api/v1/customers/{id}/notification-settings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getNotificationSettings"];
        put: operations["updateNotificationSettings"];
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
        get: operations["get_9"];
        put: operations["update_11"];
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
        put: operations["update_12"];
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
        get: operations["get_10"];
        put: operations["update_13"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/work-items/{id}/resolve-return": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resolveReturn"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/work-items/{id}/close": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["close"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/work-items/{id}/assign": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["assign"];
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
        get: operations["list_2"];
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
        get: operations["list_3"];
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
        get: operations["list_4"];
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
    "/api/v1/undelivered-events/{id}/resolve": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resolveUndelivered"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_5"];
        put?: never;
        post: operations["create_3"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/transfer": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["transfer"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/recall": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["recall"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/dispatch": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["dispatch"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/corrections": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["request"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["cancel"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/backfill-uploads": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createUpload"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/backfill-events": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["backfill"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/assign": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["assign_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tracking-links": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_11"];
        put?: never;
        post: operations["create_4"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tracking-links/{id}/revoke": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["revoke"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/system/failed-events/{id}/replay": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["replay"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/reopen-requests/{id}/reject": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["rejectReopen"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/reopen-requests/{id}/approve": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["approveReopen"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods/{id}/reopen-requests": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["requestReopen"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods/{id}/customer-confirmation": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["confirmByCustomer"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods/{id}/close": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["closePeriod"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/discrepancies/{id}/ignore": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["ignoreDiscrepancy"];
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
    "/api/v1/recurring-orders": {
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
    "/api/v1/recurring-orders/{id}/resume": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resume"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/recurring-orders/{id}/pause": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["pause"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/recurring-orders/{id}/archive": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["archive_1"];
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
        get: operations["list_7"];
        put?: never;
        post: operations["create_6"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/paperwork/{orderId}/return-to-customer": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["returnToCustomer"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/paperwork/{orderId}/receive": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["receive"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/orders": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["search"];
        put?: never;
        post: operations["create_7"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/orders/{id}/uploads": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["upload"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/orders/{id}/split": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["split"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/orders/{id}/return": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createReturn"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/orders/{id}/reschedule": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["reschedule"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/orders/{id}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["cancel_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/notifications/{id}/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["read"];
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
        get: operations["list_8"];
        put?: never;
        post: operations["create_8"];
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
        get: operations["list_9"];
        put?: never;
        post: operations["create_9"];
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
    "/api/v1/drivers/{id}/data-export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["exportDriverData"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/driver/uploads": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createDriverUpload"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/driver/push-subscriptions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["register"];
        delete: operations["delete"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/driver/events:batch": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["submitBatch"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/driver/events/undeliverable": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["reportUndeliverable"];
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
    "/api/v1/driver/client-logs": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["submitClientLogs"];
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
        get: operations["list_10"];
        put?: never;
        post: operations["create_10"];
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
    "/api/v1/corrections/{id}/reject": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["reject"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/corrections/{id}/approve": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["approve"];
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
        get: operations["list_11"];
        put?: never;
        post: operations["create_11"];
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
        get: operations["list_12"];
        put?: never;
        post: operations["create_12"];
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
        get: operations["list_13"];
        put?: never;
        post: operations["create_13"];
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
    "/api/v1/work-items": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_14"];
        put?: never;
        post?: never;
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
    "/api/v1/undelivered-events/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["undeliveredEvent"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/waybill.pdf": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["waybill"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/eligible-vehicles": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["eligibleVehicles"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/trips/{id}/eligible-drivers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["eligibleDrivers"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/system/failed-events": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_15"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/stream": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["stream"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/reopen-requests": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listReopenRequests"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listPeriods"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods/{id}/versions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getVersions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods/{id}/versions/{a}/diff/{b}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["diffVersions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods/{id}/readiness": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["readiness"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods/{id}/lines": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["getPeriodLines"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/periods/{id}/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exportPeriod"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/discrepancies": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listDiscrepancies"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/settlement/awaiting-paperwork": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["listAwaitingPaperwork"];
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
        get: operations["list_16"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/reports/shift-hours": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["shiftHours"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/reports/operations": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["operations"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/reports/operations/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exportReport"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/reports/kpis": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["kpis"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/recurring-orders/{id}/preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["preview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/paperwork": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_17"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/outbound-messages": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_18"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/orders/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["export"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/notifications": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_19"];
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
    "/api/v1/integrations": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_20"];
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
        get: operations["search_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/fleet/expiring-documents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["expiringDocuments"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/fleet-map": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["fleetMap"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/exports/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_12"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/driver/trips": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_21"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/driver/trips/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_13"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/driver/bootstrap": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["bootstrap"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/dispatch-board": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_14"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/corrections": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_22"];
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
        get: operations["search_2"];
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
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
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
        UpdateVehicleDocumentRequest: {
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            photoKeys?: string[];
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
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
        UpdateVehicleTypeRequest: {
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
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            archived?: boolean;
            /** Format: int64 */
            version: number;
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
        Outsource: {
            /** Format: uuid */
            carrierId?: string;
            carrierPlate?: string;
            driverName?: string;
            driverPhone?: string;
        };
        UpdateTripRequest: {
            orderIds: string[];
            stopSequence?: string[];
            /** Format: date-time */
            plannedStartAt?: string;
            /** Format: date-time */
            plannedEndAt?: string;
            acknowledgedWarnings?: string[];
            outsource?: components["schemas"]["Outsource"];
            /** Format: int64 */
            version: number;
        };
        TripDetailView: {
            /** Format: uuid */
            id?: string;
            code?: string;
            /** @enum {string} */
            kind?: "OWN" | "OUTSOURCED";
            /** @enum {string} */
            status?: "DRAFT" | "DISPATCHED" | "ACCEPTED" | "IN_PROGRESS" | "TRANSFERRED" | "COMPLETED" | "CANCELLED";
            /** Format: uuid */
            vehicleId?: string;
            /** Format: uuid */
            trailerId?: string;
            /** Format: uuid */
            driverId?: string;
            /** Format: date-time */
            plannedStartAt?: string;
            /** Format: date-time */
            plannedEndAt?: string;
            /** Format: int32 */
            waybillVersion?: number;
            /** Format: int64 */
            version?: number;
            stops?: components["schemas"]["TripStopView"][];
            outsource?: components["schemas"]["Outsource"];
        };
        TripStopView: {
            /** Format: uuid */
            id?: string;
            /** Format: int32 */
            seq?: number;
            /** Format: uuid */
            locationId?: string;
            addressText?: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            /** @enum {string} */
            status?: "PENDING" | "EN_ROUTE" | "ARRIVED" | "IN_SERVICE" | "DONE" | "DONE_WITH_ISSUES" | "FAILED" | "SKIPPED" | "CANCELLED" | "TRANSFERRED";
            tasks?: components["schemas"]["TripTaskView"][];
            /** @enum {string} */
            handledBy?: "DRIVER" | "WAREHOUSE" | "HIRED";
        };
        TripTaskView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            orderId?: string;
            /** Format: uuid */
            orderPointId?: string;
            /** @enum {string} */
            status?: "PENDING" | "DONE" | "DONE_WITH_ISSUES" | "FAILED" | "CANCELLED" | "TRANSFERRED";
        };
        DeviceMappingRequest: {
            deviceId: string;
            /** Format: uuid */
            vehicleId: string;
        };
        DeviceMappingsRequest: {
            mappings: components["schemas"]["DeviceMappingRequest"][];
        };
        UpdateSettingsRequest: {
            values: {
                [key: string]: unknown;
            };
        };
        SettingItem: {
            key?: string;
            /** @enum {string} */
            type?: "INTEGER" | "BOOLEAN" | "STRING" | "ENUM" | "INTEGER_LIST" | "UUID_LIST" | "OBJECT_LIST";
            value?: unknown;
            defaultValue?: unknown;
            /** Format: int32 */
            min?: number;
            /** Format: int32 */
            max?: number;
            allowedValues?: string[];
            affectsBilling?: boolean;
            /** Format: int64 */
            version?: number;
        };
        UpdatePermissionsRequest: {
            permissions: string[];
            /** Format: int64 */
            version: number;
        };
        RecurringOrderRequest: {
            name: string;
            /** Format: uuid */
            customerId: string;
            /** Format: uuid */
            contractId?: string;
            template: components["schemas"]["RecurringTemplate"];
            weekdays: number[];
            /** Format: date */
            validFrom: string;
            /** Format: date */
            validTo?: string;
            skipDates: string[];
            /** Format: int64 */
            version?: number;
        };
        RecurringTemplate: {
            /** Format: uuid */
            branchId?: string;
            /** @enum {string} */
            type?: "DELIVERY" | "RETURN" | "TRANSFER";
            customerRef?: string;
            /** @enum {string} */
            sourceChannel?: "PHONE" | "ZALO" | "WECHAT" | "EMAIL" | "OTHER";
            requestedBy?: string;
            /** Format: uuid */
            requiredVehicleTypeId?: string;
            requiredBodyType?: string;
            cargoDescription?: string;
            totalWeightKg?: number;
            totalVolumeM3?: number;
            /** Format: int32 */
            totalPackages?: number;
            /** Format: int32 */
            totalPallets?: number;
            notes?: string;
            points?: components["schemas"]["TemplatePoint"][];
            items?: components["schemas"]["TemplateItem"][];
        };
        TemplateItem: {
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            seq?: number;
            sku?: string;
            name?: string;
            unit?: string;
            quantity?: number;
            weightKg?: number;
            volumeM3?: number;
        };
        TemplatePoint: {
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            seq?: number;
            /** @enum {string} */
            type?: "PICKUP" | "DELIVERY";
            /** Format: uuid */
            partyId?: string;
            /** Format: uuid */
            locationId?: string;
            addressText?: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            contactName?: string;
            contactPhone?: string;
            windowFrom?: components["schemas"]["TemplateWindow"];
            windowTo?: components["schemas"]["TemplateWindow"];
        };
        TemplateWindow: {
            /** Format: time-local */
            time?: string;
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            dayOffset?: number;
        };
        RecurringOrderView: {
            /** Format: uuid */
            id?: string;
            name?: string;
            /** Format: uuid */
            customerId?: string;
            /** Format: uuid */
            contractId?: string;
            template?: components["schemas"]["RecurringTemplate"];
            weekdays?: number[];
            /** Format: date */
            validFrom?: string;
            /** Format: date */
            validTo?: string;
            skipDates?: string[];
            /** @enum {string} */
            status?: "ACTIVE" | "PAUSED" | "ARCHIVED";
            /** Format: date-time */
            pausedAt?: string;
            /** Format: date-time */
            archivedAt?: string;
            openError?: components["schemas"]["RunView"];
            recentRuns?: components["schemas"]["RunView"][];
            /** Format: int64 */
            version?: number;
        };
        RunView: {
            /** Format: date */
            pickupDate?: string;
            /** Format: uuid */
            orderId?: string;
            errorCode?: string;
        };
        UpdateReasonCodeRequest: {
            label: string;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            requiresPhoto?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            requiresNote?: boolean;
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            sortOrder?: number;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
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
        OrderItemRequest: {
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            seq?: number;
            sku?: string;
            name: string;
            unit: string;
            quantity: number;
            weightKg?: number;
            volumeM3?: number;
        };
        OrderPointRequest: {
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            seq?: number;
            /** @enum {string} */
            type: "PICKUP" | "DELIVERY";
            /** Format: uuid */
            partyId?: string;
            /** Format: uuid */
            locationId?: string;
            addressText?: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            contactName?: string;
            contactPhone?: string;
            /** Format: date-time */
            windowFrom?: string;
            /** Format: date-time */
            windowTo?: string;
        };
        UpdateOrderRequest: {
            /** Format: uuid */
            branchId?: string;
            /** Format: uuid */
            contractId?: string;
            customerRef?: string;
            /** @enum {string} */
            sourceChannel: "PHONE" | "ZALO" | "WECHAT" | "EMAIL" | "OTHER";
            requestedBy?: string;
            /** Format: date-time */
            requestedAt?: string;
            /** Format: uuid */
            requiredVehicleTypeId?: string;
            requiredBodyType?: string;
            cargoDescription?: string;
            totalWeightKg?: number;
            totalVolumeM3?: number;
            /** Format: int32 */
            totalPackages?: number;
            /** Format: int32 */
            totalPallets?: number;
            notes?: string;
            points: components["schemas"]["OrderPointRequest"][];
            items?: components["schemas"]["OrderItemRequest"][];
            reasonCode?: string;
            reasonNote?: string;
            /**
             * Format: int64
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            version?: number;
        };
        OrderDetailView: {
            order?: components["schemas"]["OrderSummaryView"];
            requestedBy?: string;
            /** Format: date-time */
            requestedAt?: string;
            /** Format: uuid */
            requiredVehicleTypeId?: string;
            requiredBodyType?: string;
            cargoDescription?: string;
            /** Format: date-time */
            cancelledAt?: string;
            cancelReasonCode?: string;
            notes?: string;
            points?: components["schemas"]["OrderPointView"][];
            items?: components["schemas"]["OrderItemView"][];
            children?: components["schemas"]["OrderSummaryView"][];
        };
        OrderItemView: {
            /** Format: uuid */
            id?: string;
            /** Format: int32 */
            seq?: number;
            sku?: string;
            name?: string;
            unit?: string;
            quantity?: number;
            weightKg?: number;
            volumeM3?: number;
        };
        OrderPointView: {
            /** Format: uuid */
            id?: string;
            /** Format: int32 */
            seq?: number;
            /** @enum {string} */
            type?: "PICKUP" | "DELIVERY";
            /** Format: int32 */
            attemptNo?: number;
            /** Format: uuid */
            previousPointId?: string;
            /** Format: uuid */
            partyId?: string;
            /** Format: uuid */
            locationId?: string;
            addressText?: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            contactName?: string;
            contactPhone?: string;
            /** Format: date-time */
            windowFrom?: string;
            /** Format: date-time */
            windowTo?: string;
            /** @enum {string} */
            status?: "UNPLANNED" | "PLANNED" | "IN_PROGRESS" | "DONE" | "DONE_WITH_ISSUES" | "FAILED" | "CANCELLED";
            /** Format: uuid */
            tripId?: string;
            /** @enum {string} */
            failureParty?: "COMPANY" | "CUSTOMER" | "OTHER";
        };
        OrderSummaryView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            branchId?: string;
            code?: string;
            /** @enum {string} */
            type?: "DELIVERY" | "RETURN" | "TRANSFER";
            /** Format: uuid */
            customerId?: string;
            /** Format: uuid */
            contractId?: string;
            customerRef?: string;
            /** @enum {string} */
            sourceChannel?: "PHONE" | "ZALO" | "WECHAT" | "EMAIL" | "OTHER";
            totalWeightKg?: number;
            totalVolumeM3?: number;
            /** Format: int32 */
            totalPackages?: number;
            /** Format: int32 */
            totalPallets?: number;
            paperworkRequired?: boolean;
            paperworkReturnRequired?: boolean;
            /** @enum {string} */
            status?: "UNASSIGNED" | "RESCHEDULED" | "ASSIGNED" | "PICKING_UP" | "IN_TRANSIT" | "PARTIALLY_DONE" | "FAILED" | "DONE_WITH_ISSUES" | "DONE" | "CANCELLED";
            /** Format: uuid */
            parentOrderId?: string;
            /** Format: uuid */
            returnOfOrderId?: string;
            lateCancel?: boolean;
            /** Format: date-time */
            createdAt?: string;
            /** Format: int64 */
            version?: number;
            /** Format: uuid */
            recurringOrderId?: string;
        };
        UpdateLocationRequest: {
            /** Format: uuid */
            partyId?: string;
            name?: string;
            addressText?: string;
            /**
             * Format: double
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            lat?: number;
            /**
             * Format: double
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            lng?: number;
            /** Format: int32 */
            geofenceRadiusM?: number;
            receivingHoursJson?: string;
            contactName?: string;
            contactPhone?: string;
            accessNote?: string;
            geocodeProvider?: string;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            archived?: boolean;
            /** Format: int64 */
            version: number;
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
        UpdateDriverRequest: {
            /** Format: uuid */
            branchId?: string;
            employeeCode?: string;
            /** @enum {string} */
            status?: "ACTIVE" | "SUSPENDED";
            statusNote?: string;
            /** Format: uuid */
            defaultVehicleId?: string;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            archived?: boolean;
            /** Format: int64 */
            version: number;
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
        UpdateDriverLeaveRequest: {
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
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            archived?: boolean;
            /** Format: int64 */
            version: number;
        };
        UpdateCustomerRequest: {
            code: string;
            name: string;
            taxCode?: string;
            contactName?: string;
            contactPhone?: string;
            contactEmail?: string;
            billingAddressText?: string;
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            pickupMinPhotos?: number;
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            deliveryMinPhotos?: number;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            signatureRequired?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            documentPhotoRequired?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            recipientNameRequired?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            paperworkRequired?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            paperworkReturnRequired?: boolean;
            palletReturnRequired?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            noShare?: boolean;
            /** Format: int32 */
            photoRetentionMonths?: number;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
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
            palletReturnRequired?: boolean;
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
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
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
        NotificationSettingsRequest: {
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            emailEnabled?: boolean;
            emails: string[];
            events: string[];
            /** Format: int64 */
            version: number;
        };
        NotificationSettingsView: {
            emailEnabled?: boolean;
            emails?: string[];
            events?: string[];
            /** Format: int64 */
            version?: number;
        };
        UpdateContractRequest: {
            code?: string;
            /** Format: date */
            validFrom?: string;
            /** Format: date */
            validTo?: string;
            periodType?: string;
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            periodAnchorDay?: number;
            assignmentRule?: string;
            statementTemplate?: string;
            fileKeys?: string[];
            notes?: string;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            archived?: boolean;
            /** Format: int64 */
            version: number;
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
        UpdateComplianceDocumentTypeRequest: {
            name?: string;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            hasExpiry?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            blocksAssignment?: boolean;
            appliesToKinds?: string[];
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            archived?: boolean;
            /** Format: int64 */
            version: number;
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
        UpdateCarrierRequest: {
            code?: string;
            name?: string;
            taxCode?: string;
            contactName?: string;
            contactPhone?: string;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            archived?: boolean;
            /** Format: int64 */
            version: number;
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
        ResolveReturnRequest: {
            /** @enum {string} */
            mode?: "ATTACH_TO_TRIP" | "REDELIVER" | "MANUAL";
            /** Format: uuid */
            deliveryLocationId?: string;
            /** Format: int64 */
            version: number;
        };
        WorkItemView: {
            /** Format: uuid */
            id?: string;
            type?: string;
            severity?: string;
            /** @enum {string} */
            status?: "OPEN" | "IN_PROGRESS" | "CLOSED";
            title?: string;
            /** Format: uuid */
            tripId?: string;
            /** Format: uuid */
            stopId?: string;
            /** Format: uuid */
            orderId?: string;
            /** Format: uuid */
            assigneeUserId?: string;
            /** Format: date-time */
            openedAt?: string;
            /** Format: date-time */
            closedAt?: string;
            resolutionNote?: string;
            sourceRefType?: string;
            /** Format: uuid */
            sourceRefId?: string;
            driverName?: string;
            driverPhone?: string;
            /** Format: int64 */
            version?: number;
        };
        CloseWorkItemRequest: {
            resolutionNote: string;
            /** Format: int64 */
            version: number;
        };
        AssignWorkItemRequest: {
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
        CreateVehicleDocumentRequest: {
            docType: string;
            docNo?: string;
            /** Format: date */
            issuedOn?: string;
            /** Format: date */
            expiresOn?: string;
            photoKeys?: string[];
        };
        UpdateVehicleAvailabilityRequest: {
            /** @enum {string} */
            availability: "AVAILABLE" | "MAINTENANCE" | "SUSPENDED";
            note?: string;
            /** Format: int64 */
            version: number;
        };
        CreateVehicleTypeRequest: {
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
        ResolveUndeliveredEventRequest: {
            /** @enum {string} */
            resolution: "ENTERED" | "DISMISSED";
            note?: string;
            /** Format: int64 */
            version: number;
        };
        CreateTripRequest: {
            orderIds: string[];
            /** Format: date-time */
            plannedStartAt?: string;
            /** Format: date-time */
            plannedEndAt?: string;
            /** @enum {string} */
            kind?: "OWN" | "OUTSOURCED";
            outsource?: components["schemas"]["Outsource"];
        };
        TransferTripRequest: {
            reasonCode?: string;
            reasonNote?: string;
            /** Format: int64 */
            version: number;
        };
        TransferTripResult: {
            oldTrip?: components["schemas"]["TripDetailView"];
            newTrip?: components["schemas"]["TripDetailView"];
        };
        TripVersionRequest: {
            /** Format: int64 */
            version: number;
        };
        DispatchTripRequest: {
            acknowledgedWarnings?: string[];
            /** Format: int64 */
            version: number;
        };
        RequestCorrectionBody: {
            /** Format: uuid */
            stopId?: string;
            /** @enum {string} */
            field: "ODOMETER_START" | "ODOMETER_END" | "ARRIVED_AT" | "WORK_STARTED_AT" | "DONE_AT" | "DEPARTED_AT" | "HANDLED_BY";
            newValue: string;
            reasonCode?: string;
            reasonText?: string;
        };
        CorrectionView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            tripId?: string;
            tripCode?: string;
            /** Format: uuid */
            stopId?: string;
            /** @enum {string} */
            field?: "ODOMETER_START" | "ODOMETER_END" | "ARRIVED_AT" | "WORK_STARTED_AT" | "DONE_AT" | "DEPARTED_AT" | "HANDLED_BY";
            oldValue?: string;
            newValue?: string;
            deviationPct?: number;
            reasonCode?: string;
            reasonText?: string;
            /** @enum {string} */
            status?: "APPLIED" | "PENDING_APPROVAL" | "REJECTED";
            /** Format: uuid */
            createdBy?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: uuid */
            decidedBy?: string;
            /** Format: date-time */
            decidedAt?: string;
            decisionNote?: string;
            /** Format: int64 */
            version?: number;
            baseValue?: number;
            totalDeviationPct?: number;
        };
        CancelTripRequest: {
            reasonCode?: string;
            reasonNote?: string;
            acknowledgedWarnings?: string[];
            /** Format: int64 */
            version: number;
        };
        BackfillUploadRequest: {
            key: string;
            contentType: string;
            /**
             * Format: int64
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            contentLength?: number;
            sha256: string;
        };
        PresignedUpload: {
            key?: string;
            url?: string;
            headers?: {
                [key: string]: string;
            };
            /** Format: date-time */
            expiresAt?: string;
        };
        BackfillEventRequest: {
            /** Format: uuid */
            eventId: string;
            type: string;
            /** Format: uuid */
            stopId?: string;
            /** Format: uuid */
            stopTaskId?: string;
            /** Format: date-time */
            deviceTime: string;
            payload?: {
                [key: string]: unknown;
            };
        };
        BackfillEventsRequest: {
            reasonCode?: string;
            note?: string;
            documentPhotoKeys: string[];
            events: components["schemas"]["BackfillEventRequest"][];
        };
        BackfillEventsResponse: {
            results?: components["schemas"]["DriverEventBatchItemResponse"][];
        };
        DriverEventBatchItemResponse: {
            /** Format: uuid */
            eventId?: string;
            /** @enum {string} */
            result?: "APPLIED" | "APPLIED_WITH_FLAGS" | "DUPLICATE" | "CONFLICT" | "REJECTED";
            flags?: string[];
            reasonCode?: string;
        };
        AssignTripRequest: {
            /** Format: uuid */
            vehicleId: string;
            /** Format: uuid */
            trailerId?: string;
            /** Format: uuid */
            driverId: string;
            acknowledgedWarnings?: string[];
            /** Format: int64 */
            version: number;
        };
        TrackingLinkView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            orderId?: string;
            code?: string;
            url?: string;
            /** Format: date-time */
            expiresAt?: string;
            /** Format: int64 */
            version?: number;
        };
        RevokeRequest: {
            /** Format: int64 */
            version: number;
        };
        DecideReopenBody: {
            /** Format: int64 */
            version: number;
            decisionNote?: string;
        };
        ReopenRequestView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            periodId?: string;
            reasonCode?: string;
            reasonText?: string;
            /** @enum {string} */
            status?: "PENDING" | "APPROVED" | "REJECTED";
            /** Format: uuid */
            createdBy?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: uuid */
            decidedBy?: string;
            /** Format: date-time */
            decidedAt?: string;
            decisionNote?: string;
            /** Format: int64 */
            version?: number;
        };
        RequestReopenBody: {
            /** Format: int64 */
            version: number;
            reasonCode?: string;
            reasonText?: string;
        };
        CustomerConfirmationBody: {
            /** Format: int64 */
            version: number;
            /** Format: date */
            confirmedOn: string;
            confirmedBy?: string;
            note?: string;
        };
        PeriodView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            customerId?: string;
            customerName?: string;
            /** Format: uuid */
            contractId?: string;
            contractCode?: string;
            statementTemplate?: string;
            /** Format: date */
            periodStart?: string;
            /** Format: date */
            periodEnd?: string;
            /** @enum {string} */
            status?: "OPEN" | "CLOSED" | "REOPEN_REQUESTED";
            /** Format: int32 */
            currentVersion?: number;
            /** Format: date */
            customerConfirmedOn?: string;
            customerConfirmedBy?: string;
            customerConfirmationNote?: string;
            /** Format: int32 */
            lineCount?: number;
            /** Format: int64 */
            version?: number;
        };
        ClosePeriodBody: {
            /** Format: int64 */
            version: number;
            acknowledgedWarnings?: string[];
        };
        CloseResult: {
            period?: components["schemas"]["PeriodView"];
            version?: components["schemas"]["VersionSummaryView"];
        };
        VersionSummaryView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            periodId?: string;
            /** Format: int32 */
            versionNo?: number;
            /** Format: date-time */
            closedAt?: string;
            /** Format: uuid */
            closedBy?: string;
            /** Format: int32 */
            lineCount?: number;
            checksum?: string;
        };
        IgnoreDiscrepancyBody: {
            /** Format: int64 */
            version: number;
            note?: string;
        };
        DiscrepancyView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            periodId?: string;
            customerName?: string;
            /** Format: date */
            periodStart?: string;
            /** Format: date */
            periodEnd?: string;
            /** Format: int32 */
            periodVersion?: number;
            /** Format: uuid */
            orderId?: string;
            orderCode?: string;
            changes?: components["schemas"]["FieldChange"][];
            /** Format: date-time */
            detectedAt?: string;
            /** @enum {string} */
            status?: "OPEN" | "RESOLVED" | "IGNORED";
            /** Format: uuid */
            resolvedBy?: string;
            /** Format: date-time */
            resolvedAt?: string;
            note?: string;
            /** Format: int64 */
            version?: number;
        };
        FieldChange: {
            field?: string;
            before?: string;
            after?: string;
        };
        ArchiveRoleRequest: {
            /** Format: int64 */
            version: number;
        };
        RecurringVersionRequest: {
            /**
             * Format: int64
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            version?: number;
        };
        CreateReasonCodeRequest: {
            groupCode: string;
            code: string;
            label: string;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            requiresPhoto?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            requiresNote?: boolean;
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            sortOrder?: number;
        };
        PaperworkActionRequest: {
            /** Format: int64 */
            version: number;
            note?: string;
        };
        PaperworkView: {
            /** Format: uuid */
            orderId?: string;
            orderCode?: string;
            /** Format: uuid */
            customerId?: string;
            /** Format: uuid */
            driverId?: string;
            /** @enum {string} */
            status?: "NOT_REQUIRED" | "NOT_COLLECTED" | "COLLECTED_BY_DRIVER" | "RECEIVED_BY_OFFICE" | "RETURNED_TO_CUSTOMER";
            returnRequired?: boolean;
            /** Format: date-time */
            collectedAt?: string;
            /** Format: date-time */
            receivedAt?: string;
            /** Format: date-time */
            returnedAt?: string;
            note?: string;
            /** Format: int64 */
            version?: number;
        };
        CreateOrderRequest: {
            /** Format: uuid */
            branchId?: string;
            /** @enum {string} */
            type: "DELIVERY" | "RETURN" | "TRANSFER";
            /** Format: uuid */
            customerId: string;
            /** Format: uuid */
            contractId?: string;
            customerRef?: string;
            /** @enum {string} */
            sourceChannel: "PHONE" | "ZALO" | "WECHAT" | "EMAIL" | "OTHER";
            requestedBy?: string;
            /** Format: date-time */
            requestedAt?: string;
            /** Format: uuid */
            requiredVehicleTypeId?: string;
            requiredBodyType?: string;
            cargoDescription?: string;
            totalWeightKg?: number;
            totalVolumeM3?: number;
            /** Format: int32 */
            totalPackages?: number;
            /** Format: int32 */
            totalPallets?: number;
            notes?: string;
            points: components["schemas"]["OrderPointRequest"][];
            items?: components["schemas"]["OrderItemRequest"][];
        };
        OrderUploadRequest: {
            contentType: string;
            /**
             * Format: int64
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            contentLength?: number;
        };
        OrderUploadView: {
            key?: string;
            url?: string;
            headers?: {
                [key: string]: string;
            };
            /** Format: date-time */
            expiresAt?: string;
        };
        SplitChildRequest: {
            weightKg?: number;
            volumeM3?: number;
            /** Format: int32 */
            packages?: number;
            /** Format: int32 */
            pallets?: number;
            notes?: string;
        };
        SplitOrderRequest: {
            children: components["schemas"]["SplitChildRequest"][];
        };
        ReturnOrderRequest: {
            reasonCode?: string;
            reasonNote?: string;
            photoKeys?: string[];
        };
        RescheduleOrderRequest: {
            /** Format: uuid */
            pointId: string;
            /** Format: date-time */
            windowFrom?: string;
            /** Format: date-time */
            windowTo?: string;
            reasonCode?: string;
            reasonNote?: string;
            /**
             * Format: int64
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            version?: number;
        };
        CancelOrderRequest: {
            reasonCode?: string;
            reasonNote?: string;
            /**
             * Format: int64
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            version?: number;
        };
        NotificationView: {
            /** Format: uuid */
            id?: string;
            type?: string;
            priority?: string;
            title?: string;
            refType?: string;
            /** Format: uuid */
            refId?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            readAt?: string;
        };
        ChangePasswordRequest: {
            currentPassword: string;
            newPassword: string;
        };
        CreateLocationRequest: {
            /** Format: uuid */
            partyId?: string;
            name?: string;
            addressText?: string;
            /**
             * Format: double
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            lat?: number;
            /**
             * Format: double
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            lng?: number;
            /** Format: int32 */
            geofenceRadiusM?: number;
            receivingHoursJson?: string;
            contactName?: string;
            contactPhone?: string;
            accessNote?: string;
            geocodeProvider?: string;
        };
        CreateDriverRequest: {
            /** Format: uuid */
            branchId?: string;
            /** Format: uuid */
            userId?: string;
            employeeCode?: string;
            /** Format: uuid */
            defaultVehicleId?: string;
        };
        CreateDriverLeaveRequest: {
            /** Format: date */
            fromDate: string;
            /** Format: date */
            toDate: string;
            note?: string;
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
        DriverDataExportJob: {
            /** Format: uuid */
            jobId?: string;
            status?: string;
        };
        DriverUploadRequest: {
            key: string;
            contentType: string;
            /**
             * Format: int64
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            contentLength?: number;
            sha256: string;
        };
        PushSubscriptionRequest: {
            /** Format: uuid */
            deviceId: string;
            /** @enum {string} */
            channel?: "WEB_PUSH" | "APNS";
            endpoint?: string;
            p256dh?: string;
            auth?: string;
            apnsToken?: string;
        };
        DriverEventItemRequest: {
            /** Format: uuid */
            eventId: string;
            type: string;
            /** Format: uuid */
            tripId?: string;
            /** Format: uuid */
            stopId?: string;
            /** Format: uuid */
            stopTaskId?: string;
            /** Format: date-time */
            deviceTime: string;
            location?: components["schemas"]["DriverEventLocationInput"];
            appVersion?: string;
            payload?: {
                [key: string]: unknown;
            };
        };
        DriverEventLocationInput: {
            /** Format: double */
            lat: number;
            /** Format: double */
            lon: number;
            /** Format: int32 */
            accuracyM?: number;
        };
        DriverEventsBatchRequest: {
            /** Format: uuid */
            deviceId: string;
            events: components["schemas"]["DriverEventItemRequest"][];
        };
        DriverEventsBatchResponse: {
            results?: components["schemas"]["DriverEventBatchItemResponse"][];
            /** Format: date-time */
            serverTime?: string;
        };
        UndeliverableEventRequest: {
            eventId: string;
            type?: string;
            tripId?: string;
            stopId?: string;
            stopTaskId?: string;
            deviceTime?: string;
            appVersion?: string;
            reasonCode?: string;
            payload?: {
                [key: string]: unknown;
            };
        };
        UndeliverableEventsRequest: {
            /** Format: uuid */
            deviceId: string;
            events: components["schemas"]["UndeliverableEventRequest"][];
        };
        UndeliverableEventsResponse: {
            accepted?: string[];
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
        DriverClientLogEntryRequest: {
            level: string;
            code: string;
            message: string;
            /** Format: date-time */
            occurredAt?: string;
            appVersion?: string;
        };
        DriverClientLogsRequest: {
            /** Format: uuid */
            deviceId: string;
            entries: components["schemas"]["DriverClientLogEntryRequest"][];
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
            palletReturnRequired?: boolean;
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
        DecideCorrectionBody: {
            /** Format: int64 */
            version: number;
            decisionNote?: string;
        };
        CreateContractRequest: {
            /** Format: uuid */
            customerId?: string;
            code?: string;
            /** Format: date */
            validFrom?: string;
            /** Format: date */
            validTo?: string;
            periodType?: string;
            /**
             * Format: int32
             * @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.
             */
            periodAnchorDay?: number;
            assignmentRule?: string;
            statementTemplate?: string;
            fileKeys?: string[];
            notes?: string;
        };
        CreateComplianceDocumentTypeRequest: {
            code?: string;
            /** @enum {string} */
            ownerType?: "VEHICLE" | "DRIVER";
            name?: string;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            hasExpiry?: boolean;
            /** @description Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST. */
            blocksAssignment?: boolean;
            appliesToKinds?: string[];
        };
        CreateCarrierRequest: {
            code?: string;
            name?: string;
            taxCode?: string;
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
        PageResultWorkItemView: {
            items?: components["schemas"]["WorkItemView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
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
        UndeliveredEventView: {
            /** Format: uuid */
            id?: string;
            type?: string;
            /** Format: uuid */
            tripId?: string;
            /** Format: uuid */
            stopId?: string;
            /** Format: uuid */
            stopTaskId?: string;
            /** Format: date-time */
            deviceTime?: string;
            /** Format: date-time */
            receivedAt?: string;
            reasonCode?: string;
            payload?: {
                [key: string]: unknown;
            };
            photos?: components["schemas"]["UndeliveredPhoto"][];
            canEnter?: boolean;
            resolution?: string;
            resolutionNote?: string;
            /** Format: int64 */
            version?: number;
        };
        UndeliveredPhoto: {
            key?: string;
            /** @enum {string} */
            kind?: "PHOTO" | "SIGNATURE" | "DOCUMENT_PHOTO" | "ODOMETER_PHOTO";
            checked?: boolean;
            uploaded?: boolean;
            usableAsDocument?: boolean;
        };
        PageResultTripSummaryView: {
            items?: components["schemas"]["TripSummaryView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        TripSummaryView: {
            /** Format: uuid */
            id?: string;
            code?: string;
            /** @enum {string} */
            kind?: "OWN" | "OUTSOURCED";
            /** @enum {string} */
            status?: "DRAFT" | "DISPATCHED" | "ACCEPTED" | "IN_PROGRESS" | "TRANSFERRED" | "COMPLETED" | "CANCELLED";
            /** Format: uuid */
            vehicleId?: string;
            /** Format: uuid */
            trailerId?: string;
            /** Format: uuid */
            driverId?: string;
            /** Format: date-time */
            plannedStartAt?: string;
            /** Format: date-time */
            plannedEndAt?: string;
            /** Format: date-time */
            firstSeenAt?: string;
            /** Format: date-time */
            referenceAt?: string;
            /** Format: int64 */
            version?: number;
        };
        EligibleVehicleView: {
            /** Format: uuid */
            vehicleId?: string;
            plate?: string;
            kind?: string;
            reasons?: string[];
            warnings?: string[];
        };
        EligibleDriverView: {
            /** Format: uuid */
            driverId?: string;
            fullName?: string;
            reasons?: string[];
            warnings?: string[];
            defaultForVehicle?: boolean;
        };
        DeviceMappingView: {
            deviceId?: string;
            /** Format: uuid */
            vehicleId?: string;
            plate?: string;
            /** Format: date-time */
            activeFrom?: string;
        };
        FailedEventView: {
            /** Format: uuid */
            id?: string;
            listener?: string;
            eventType?: string;
            /** Format: int32 */
            attempts?: number;
            /** Format: date-time */
            publishedAt?: string;
            replayable?: boolean;
        };
        FailedEventsView: {
            /** Format: int64 */
            total?: number;
            items?: components["schemas"]["FailedEventView"][];
        };
        SseEmitter: {
            /** Format: int64 */
            timeout?: number;
        };
        PageResultReopenRequestView: {
            items?: components["schemas"]["ReopenRequestView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        PageResultPeriodView: {
            items?: components["schemas"]["PeriodView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        OrderDiff: {
            /** Format: uuid */
            orderId?: string;
            orderCode?: string;
            /** @enum {string} */
            kind?: "ADDED" | "REMOVED" | "CHANGED";
            before?: components["schemas"]["StatementVersionLine"];
            after?: components["schemas"]["StatementVersionLine"];
            changes?: components["schemas"]["FieldChange"][];
        };
        ProofRef: {
            /** Format: uuid */
            proofId?: string;
            kind?: string;
            s3Key?: string;
        };
        StatementLineData: {
            /** Format: uuid */
            orderId?: string;
            orderCode?: string;
            customerRef?: string;
            orderType?: string;
            orderStatus?: string;
            /** Format: date-time */
            completedAt?: string;
            lateCancel?: boolean;
            cancelReasonCode?: string;
            /** Format: uuid */
            parentOrderId?: string;
            /** Format: uuid */
            returnOfOrderId?: string;
            returnOrderIds?: string[];
            /** Format: uuid */
            tripId?: string;
            tripCode?: string;
            tripKind?: string;
            outsourced?: boolean;
            vehiclePlate?: string;
            vehicleTypeName?: string;
            trips?: components["schemas"]["TripSummary"][];
            pickupPlaces?: string[];
            deliveryPlaces?: string[];
            /** Format: int32 */
            stopCount?: number;
            totalKm?: number;
            loadedKm?: number;
            emptyKm?: number;
            /** Format: int32 */
            overnightCount?: number;
            weightKg?: number;
            volumeM3?: number;
            /** Format: int32 */
            packages?: number;
            /** Format: int32 */
            pallets?: number;
            /** Format: int32 */
            redeliveryCustomer?: number;
            /** Format: int32 */
            redeliveryCompany?: number;
            factFlags?: string[];
            paperworkStatus?: string;
            /** Format: date-time */
            paperworkReceivedAt?: string;
            stops?: components["schemas"]["StopDetail"][];
        };
        StatementVersionDiff: {
            /** Format: int32 */
            fromVersion?: number;
            /** Format: int32 */
            toVersion?: number;
            /** Format: int32 */
            addedCount?: number;
            /** Format: int32 */
            removedCount?: number;
            /** Format: int32 */
            changedCount?: number;
            /** Format: int32 */
            unchangedCount?: number;
            diffs?: components["schemas"]["OrderDiff"][];
        };
        StatementVersionLine: {
            /** Format: uuid */
            orderId?: string;
            /** Format: uuid */
            tripId?: string;
            flags?: string[];
            data?: components["schemas"]["StatementLineData"];
        };
        StopDetail: {
            /** Format: uuid */
            orderPointId?: string;
            /** Format: uuid */
            stopId?: string;
            /** Format: uuid */
            tripId?: string;
            tripCode?: string;
            vehiclePlate?: string;
            pointType?: string;
            /** Format: int32 */
            seq?: number;
            /** Format: int32 */
            attemptNo?: number;
            placeName?: string;
            /** Format: date-time */
            arrivedAt?: string;
            /** Format: date-time */
            workStartedAt?: string;
            /** Format: date-time */
            completedAt?: string;
            /** Format: date-time */
            departedAt?: string;
            /** Format: int32 */
            waitMin?: number;
            /** Format: int32 */
            handlingMin?: number;
            handledBy?: string;
            recipientName?: string;
            result?: string;
            backfilled?: boolean;
            proofs?: components["schemas"]["ProofRef"][];
            /** Format: int32 */
            palletsDelivered?: number;
            /** Format: int32 */
            palletsReturned?: number;
        };
        TripSummary: {
            /** Format: uuid */
            tripId?: string;
            tripCode?: string;
            kind?: string;
            vehiclePlate?: string;
            vehicleTypeName?: string;
            /** Format: date-time */
            completedAt?: string;
            /** Format: int32 */
            orderCount?: number;
        };
        Finding: {
            /** @enum {string} */
            code?: "EVENTS_UNPROCESSED" | "PERIOD_NOT_ENDED" | "CORRECTION_PENDING" | "DISCREPANCY_OPEN" | "TRIP_NOT_COMPLETED" | "ORDER_NOT_FINAL" | "TRIP_DATA_ANOMALY" | "PAPERWORK_MISSING" | "HANDLED_BY_MISSING";
            /** @enum {string} */
            severity?: "BLOCKER" | "WARNING";
            /** Format: int64 */
            count?: number;
            /** Format: date */
            periodEnd?: string;
            orders?: components["schemas"]["OrderRef"][];
        };
        OrderRef: {
            /** Format: uuid */
            orderId?: string;
            orderCode?: string;
        };
        PeriodReadiness: {
            findings?: components["schemas"]["Finding"][];
        };
        LineView: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            periodId?: string;
            /** Format: uuid */
            customerId?: string;
            customerName?: string;
            /** Format: uuid */
            contractId?: string;
            contractCode?: string;
            /** Format: uuid */
            orderId?: string;
            /** Format: uuid */
            tripId?: string;
            flags?: string[];
            data?: components["schemas"]["StatementLineData"];
            /** Format: date-time */
            updatedAt?: string;
            /** Format: int64 */
            version?: number;
        };
        PeriodLinesView: {
            period?: components["schemas"]["PeriodView"];
            lines?: components["schemas"]["LineView"][];
        };
        StatementExportJob: {
            /** Format: uuid */
            jobId?: string;
            status?: string;
        };
        PageResultDiscrepancyView: {
            items?: components["schemas"]["DiscrepancyView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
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
        DriverShiftHours: {
            /** Format: uuid */
            driverUserId?: string;
            driverName?: string;
            /** Format: int64 */
            shifts?: number;
            /** Format: int64 */
            openShifts?: number;
            /** Format: int64 */
            workedMinutes?: number;
            /** Format: int64 */
            overtimeMinutes?: number;
            lines?: components["schemas"]["ShiftLine"][];
        };
        ShiftHoursReport: {
            /** Format: date */
            from?: string;
            /** Format: date */
            to?: string;
            drivers?: components["schemas"]["DriverShiftHours"][];
        };
        ShiftLine: {
            /** Format: uuid */
            shiftId?: string;
            /** Format: date */
            businessDate?: string;
            shiftType?: string;
            /** Format: date-time */
            startedAt?: string;
            /** Format: date-time */
            endedAt?: string;
            endReason?: string;
            /** Format: int64 */
            workedMinutes?: number;
            /** Format: int64 */
            overtimeMinutes?: number;
        };
        OperationsReport: {
            /** Format: date */
            from?: string;
            /** Format: date */
            to?: string;
            /** @enum {string} */
            groupBy?: "DAY" | "VEHICLE" | "DRIVER" | "CUSTOMER";
            rows?: components["schemas"]["OperationsRow"][];
        };
        OperationsRow: {
            key?: string;
            label?: string;
            /** Format: int64 */
            completedTrips?: number;
            kmValid?: components["schemas"]["Ratio"];
            backfilled?: components["schemas"]["Ratio"];
            evidenceComplete?: components["schemas"]["Ratio"];
            onTime?: components["schemas"]["Ratio"];
            withException?: components["schemas"]["Ratio"];
            totalKm?: number;
            emptyKm?: number;
            /** Format: int64 */
            vehicleUsedDays?: number;
        };
        Ratio: {
            numerator?: number;
            denominator?: number;
            percent?: number;
        };
        ReportExportJob: {
            /** Format: uuid */
            jobId?: string;
            status?: string;
        };
        DurationStats: {
            customerName?: string;
            locationName?: string;
            /** Format: int64 */
            stops?: number;
            waitMedianMin?: number;
            waitP90Min?: number;
            handlingMedianMin?: number;
            handlingP90Min?: number;
        };
        ExceptionCount: {
            type?: string;
            reasonCode?: string;
            /** Format: int64 */
            trips?: number;
        };
        Kpi: {
            value?: components["schemas"]["Ratio"];
            /** Format: int32 */
            targetPercent?: number;
        };
        KpiReport: {
            /** Format: date */
            from?: string;
            /** Format: date */
            to?: string;
            /** Format: int64 */
            completedTrips?: number;
            evidenceComplete?: components["schemas"]["Kpi"];
            kmValid?: components["schemas"]["Kpi"];
            backfilled?: components["schemas"]["Kpi"];
            onTime?: components["schemas"]["Kpi"];
            firstAttempt?: components["schemas"]["Kpi"];
            /** Format: int64 */
            customerRescheduledOrders?: number;
            paperworkOnTime?: components["schemas"]["Kpi"];
            withException?: components["schemas"]["Kpi"];
            vehicleUsage?: components["schemas"]["Kpi"];
            emptyKm?: components["schemas"]["Kpi"];
            devicePosition?: components["schemas"]["Kpi"];
            syncedWithin2Min?: components["schemas"]["Kpi"];
            dispatchMedianMin?: number;
            durations?: components["schemas"]["DurationStats"][];
            exceptions?: components["schemas"]["ExceptionCount"][];
        };
        PreviewDay: {
            /** Format: date */
            pickupDate?: string;
            /** Format: uuid */
            orderId?: string;
            errorCode?: string;
        };
        PreviewView: {
            days?: components["schemas"]["PreviewDay"][];
            recentErrors?: components["schemas"]["RunView"][];
        };
        PageResultPaperworkView: {
            items?: components["schemas"]["PaperworkView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        OutboundMessageView: {
            /** Format: uuid */
            id?: string;
            channel?: string;
            recipient?: string;
            status?: string;
            errorCode?: string;
            /** Format: date-time */
            sentAt?: string;
            /** Format: date-time */
            createdAt?: string;
        };
        PageResultOrderSummaryView: {
            items?: components["schemas"]["OrderSummaryView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
        };
        ExportOrdersView: {
            /** Format: uuid */
            jobId?: string;
            status?: string;
        };
        PageResultNotificationView: {
            items?: components["schemas"]["NotificationView"][];
            /** Format: int32 */
            page?: number;
            /** Format: int32 */
            size?: number;
            /** Format: int64 */
            total?: number;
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
        IntegrationView: {
            /** @enum {string} */
            name?: "PUSH" | "EMAIL" | "GEOCODING" | "VEHICLE_TRACKING" | "FILE_STORAGE";
            /** @enum {string} */
            state?: "ON" | "OFF";
            /** Format: date-time */
            lastSuccessAt?: string;
            /** Format: date-time */
            lastErrorAt?: string;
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
        ExpiringDocumentView: {
            /** Format: uuid */
            documentId?: string;
            ownerType?: string;
            /** Format: uuid */
            ownerId?: string;
            ownerLabel?: string;
            docTypeName?: string;
            /** Format: date */
            expiresOn?: string;
            /** Format: int32 */
            daysLeft?: number;
        };
        VehiclePosition: {
            /** Format: uuid */
            vehicleId?: string;
            source?: string;
            /** Format: date-time */
            recordedAt?: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lon?: number;
            /** Format: float */
            speedKmh?: number;
            /** Format: int32 */
            headingDeg?: number;
        };
        ExportJobView: {
            /** Format: uuid */
            id?: string;
            kind?: string;
            status?: string;
            downloadUrl?: string;
            /** Format: date-time */
            expiresAt?: string;
            errorCode?: string;
            /** Format: date-time */
            createdAt?: string;
            /** Format: date-time */
            finishedAt?: string;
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
        DriverTrip: {
            /** Format: uuid */
            id?: string;
            code?: string;
            status?: string;
            /** Format: int32 */
            waybillVersion?: number;
            /** Format: date-time */
            plannedStartAt?: string;
            /** Format: date-time */
            plannedEndAt?: string;
            /** Format: date-time */
            startedAt?: string;
            /** Format: date-time */
            completedAt?: string;
            odometerStartKm?: number;
            operator?: components["schemas"]["DriverTripOperator"];
            vehiclePlate?: string;
            trailerPlate?: string;
            driverName?: string;
            orders?: components["schemas"]["DriverTripOrder"][];
            stops?: components["schemas"]["DriverTripStop"][];
        };
        DriverTripItem: {
            /** Format: uuid */
            id?: string;
            name?: string;
            unit?: string;
            quantity?: number;
            weightKg?: number;
        };
        DriverTripOperator: {
            name?: string;
            transportLicenseNo?: string;
            addressText?: string;
            phone?: string;
        };
        DriverTripOrder: {
            /** Format: uuid */
            id?: string;
            code?: string;
            customerName?: string;
            contractCode?: string;
            cargoDescription?: string;
            totalWeightKg?: number;
            totalVolumeM3?: number;
            /** Format: int32 */
            totalPackages?: number;
            items?: components["schemas"]["DriverTripItem"][];
        };
        DriverTripStop: {
            /** Format: uuid */
            id?: string;
            /** Format: int32 */
            seq?: number;
            /** Format: int32 */
            actualSeq?: number;
            addressText?: string;
            /** Format: double */
            lat?: number;
            /** Format: double */
            lng?: number;
            /** Format: int32 */
            geofenceRadiusM?: number;
            status?: string;
            /** Format: date-time */
            arrivedAt?: string;
            /** Format: date-time */
            workStartedAt?: string;
            /** Format: date-time */
            departedAt?: string;
            handledBy?: string;
            tasks?: components["schemas"]["DriverTripTask"][];
        };
        DriverTripTask: {
            /** Format: uuid */
            id?: string;
            /** Format: uuid */
            orderId?: string;
            type?: string;
            status?: string;
            /** Format: date-time */
            completedAt?: string;
            recipientName?: string;
            /** Format: int32 */
            requiredPhotos?: number;
            signatureRequired?: boolean;
            documentPhotoRequired?: boolean;
            recipientNameRequired?: boolean;
            paperworkCollectRequired?: boolean;
            palletReturnRequired?: boolean;
            contactName?: string;
            contactPhone?: string;
            /** Format: date-time */
            windowFrom?: string;
            /** Format: date-time */
            windowTo?: string;
        };
        DriverTripsPage: {
            trips?: components["schemas"]["DriverTrip"][];
            visibleTripIds?: string[];
            nextCursor?: string;
        };
        DriverBootstrapConsentView: {
            active?: boolean;
            policyVersion?: string;
            /** Format: date-time */
            grantedAt?: string;
            /** Format: date-time */
            withdrawnAt?: string;
        };
        DriverBootstrapReasonCodeView: {
            /** Format: uuid */
            id?: string;
            groupCode?: string;
            code?: string;
            label?: string;
            requiresPhoto?: boolean;
            requiresNote?: boolean;
            /** Format: int32 */
            sortOrder?: number;
        };
        DriverBootstrapResponse: {
            openShift?: components["schemas"]["DriverOpenShiftView"];
            settings?: components["schemas"]["DriverBootstrapSettingsView"];
            reasonCodes?: components["schemas"]["DriverBootstrapReasonCodeView"][];
            consent?: components["schemas"]["DriverBootstrapConsentView"];
            /** Format: date-time */
            serverTime?: string;
            vapidPublicKey?: string;
        };
        DriverBootstrapSettingsView: {
            /** Format: int32 */
            syncPendingWarnMin?: number;
            driverMinAppVersion?: string;
            sosHotline?: string;
            /** Format: int32 */
            driverHistoryDays?: number;
            /** Format: int32 */
            shiftAutoCloseIdleH?: number;
        };
        DriverOpenShiftView: {
            /** Format: uuid */
            id?: string;
            /** Format: date-time */
            startedAt?: string;
            /** Format: date-time */
            lastActivityAt?: string;
        };
        BoardTripView: {
            /** Format: uuid */
            id?: string;
            code?: string;
            /** @enum {string} */
            status?: "DRAFT" | "DISPATCHED" | "ACCEPTED" | "IN_PROGRESS" | "TRANSFERRED" | "COMPLETED" | "CANCELLED";
            /** Format: uuid */
            vehicleId?: string;
            /** Format: uuid */
            trailerId?: string;
            /** Format: uuid */
            driverId?: string;
            driverName?: string;
            /** Format: date-time */
            plannedStartAt?: string;
            /** Format: date-time */
            plannedEndAt?: string;
            /** Format: date-time */
            firstSeenAt?: string;
            /** Format: int32 */
            stopCount?: number;
            /** Format: int32 */
            finishedStopCount?: number;
            nextStopAddress?: string;
            /** Format: int64 */
            version?: number;
        };
        BoardVehicleView: {
            /** Format: uuid */
            id?: string;
            plate?: string;
            kind?: string;
            availability?: string;
        };
        DispatchBoardView: {
            /** Format: date */
            date?: string;
            trips?: components["schemas"]["BoardTripView"][];
            waitingOrders?: components["schemas"]["WaitingOrderView"][];
            /** Format: int64 */
            waitingTotal?: number;
            vehicles?: components["schemas"]["BoardVehicleView"][];
        };
        WaitingOrderView: {
            /** Format: uuid */
            id?: string;
            code?: string;
            status?: string;
            customerName?: string;
            cargoDescription?: string;
            totalWeightKg?: number;
            totalVolumeM3?: number;
            /** Format: int32 */
            totalPallets?: number;
            pickupAddress?: string;
            deliveryAddress?: string;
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
        PageResultCorrectionView: {
            items?: components["schemas"]["CorrectionView"][];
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
                    "*/*": components["schemas"]["TripDetailView"];
                };
            };
        };
    };
    update_3: {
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
                "application/json": components["schemas"]["UpdateTripRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TripDetailView"];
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
                    "*/*": components["schemas"]["DeviceMappingView"][];
                };
            };
        };
    };
    replace: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DeviceMappingsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    list_1: {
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
    update_4: {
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
                    "*/*": components["schemas"]["RecurringOrderView"];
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
                "application/json": components["schemas"]["RecurringOrderRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecurringOrderView"];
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
                    "*/*": components["schemas"]["OrderDetailView"];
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
                "application/json": components["schemas"]["UpdateOrderRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetailView"];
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
                    "*/*": components["schemas"]["LocationView"];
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
                    "*/*": components["schemas"]["DriverDto"];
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
    get_8: {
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
    getNotificationSettings: {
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
                    "*/*": components["schemas"]["NotificationSettingsView"];
                };
            };
        };
    };
    updateNotificationSettings: {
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
                "application/json": components["schemas"]["NotificationSettingsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["NotificationSettingsView"];
                };
            };
        };
    };
    get_9: {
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
    update_11: {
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
    update_12: {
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
    get_10: {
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
    update_13: {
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
    resolveReturn: {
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
                "application/json": components["schemas"]["ResolveReturnRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["WorkItemView"];
                };
            };
        };
    };
    close: {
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
                "application/json": components["schemas"]["CloseWorkItemRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["WorkItemView"];
                };
            };
        };
    };
    assign: {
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
                "application/json": components["schemas"]["AssignWorkItemRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["WorkItemView"];
                };
            };
        };
    };
    list_2: {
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
    list_3: {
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
    list_4: {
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
    resolveUndelivered: {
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
                "application/json": components["schemas"]["ResolveUndeliveredEventRequest"];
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
                date?: string;
                status?: "DRAFT" | "DISPATCHED" | "ACCEPTED" | "IN_PROGRESS" | "TRANSFERRED" | "COMPLETED" | "CANCELLED";
                code?: string;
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
                    "*/*": components["schemas"]["PageResultTripSummaryView"];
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
                "application/json": components["schemas"]["CreateTripRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TripDetailView"];
                };
            };
        };
    };
    transfer: {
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
                "application/json": components["schemas"]["TransferTripRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TransferTripResult"];
                };
            };
        };
    };
    recall: {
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
                "application/json": components["schemas"]["TripVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TripDetailView"];
                };
            };
        };
    };
    dispatch: {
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
                "application/json": components["schemas"]["DispatchTripRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TripDetailView"];
                };
            };
        };
    };
    request: {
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
                "application/json": components["schemas"]["RequestCorrectionBody"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionView"];
                };
            };
        };
    };
    cancel: {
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
                "application/json": components["schemas"]["CancelTripRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TripDetailView"];
                };
            };
        };
    };
    createUpload: {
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
                "application/json": components["schemas"]["BackfillUploadRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PresignedUpload"];
                };
            };
        };
    };
    backfill: {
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
                "application/json": components["schemas"]["BackfillEventsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["BackfillEventsResponse"];
                };
            };
        };
    };
    assign_1: {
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
                "application/json": components["schemas"]["AssignTripRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["TripDetailView"];
                };
            };
        };
    };
    get_11: {
        parameters: {
            query: {
                orderId: string;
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
                    "*/*": components["schemas"]["TrackingLinkView"];
                };
            };
        };
    };
    create_4: {
        parameters: {
            query: {
                orderId: string;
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
                    "*/*": components["schemas"]["TrackingLinkView"];
                };
            };
        };
    };
    revoke: {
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
                "application/json": components["schemas"]["RevokeRequest"];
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
    replay: {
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
            /** @description Accepted */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    rejectReopen: {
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
                "application/json": components["schemas"]["DecideReopenBody"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReopenRequestView"];
                };
            };
        };
    };
    approveReopen: {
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
                "application/json": components["schemas"]["DecideReopenBody"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReopenRequestView"];
                };
            };
        };
    };
    requestReopen: {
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
                "application/json": components["schemas"]["RequestReopenBody"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["ReopenRequestView"];
                };
            };
        };
    };
    confirmByCustomer: {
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
                "application/json": components["schemas"]["CustomerConfirmationBody"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PeriodView"];
                };
            };
        };
    };
    closePeriod: {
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
                "application/json": components["schemas"]["ClosePeriodBody"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CloseResult"];
                };
            };
        };
    };
    ignoreDiscrepancy: {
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
                "application/json": components["schemas"]["IgnoreDiscrepancyBody"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DiscrepancyView"];
                };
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
    list_6: {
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
                    "*/*": components["schemas"]["RecurringOrderView"][];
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
                "application/json": components["schemas"]["RecurringOrderRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecurringOrderView"];
                };
            };
        };
    };
    resume: {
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
                "application/json": components["schemas"]["RecurringVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecurringOrderView"];
                };
            };
        };
    };
    pause: {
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
                "application/json": components["schemas"]["RecurringVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecurringOrderView"];
                };
            };
        };
    };
    archive_1: {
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
                "application/json": components["schemas"]["RecurringVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["RecurringOrderView"];
                };
            };
        };
    };
    list_7: {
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
    create_6: {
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
    returnToCustomer: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                orderId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PaperworkActionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaperworkView"];
                };
            };
        };
    };
    receive: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                orderId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PaperworkActionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PaperworkView"];
                };
            };
        };
    };
    search: {
        parameters: {
            query?: {
                q?: string;
                status?: "UNASSIGNED" | "RESCHEDULED" | "ASSIGNED" | "PICKING_UP" | "IN_TRANSIT" | "PARTIALLY_DONE" | "FAILED" | "DONE_WITH_ISSUES" | "DONE" | "CANCELLED";
                customerId?: string;
                branchId?: string;
                fromDate?: string;
                toDate?: string;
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
                    "*/*": components["schemas"]["PageResultOrderSummaryView"];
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
                "application/json": components["schemas"]["CreateOrderRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetailView"];
                };
            };
        };
    };
    upload: {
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
                "application/json": components["schemas"]["OrderUploadRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderUploadView"];
                };
            };
        };
    };
    split: {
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
                "application/json": components["schemas"]["SplitOrderRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderSummaryView"][];
                };
            };
        };
    };
    createReturn: {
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
                "application/json": components["schemas"]["ReturnOrderRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetailView"];
                };
            };
        };
    };
    reschedule: {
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
                "application/json": components["schemas"]["RescheduleOrderRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetailView"];
                };
            };
        };
    };
    cancel_1: {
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
                "application/json": components["schemas"]["CancelOrderRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["OrderDetailView"];
                };
            };
        };
    };
    read: {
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
                    "*/*": components["schemas"]["NotificationView"];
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
    list_8: {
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
    create_8: {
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
    list_9: {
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
    create_9: {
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
    exportDriverData: {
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
                    "*/*": components["schemas"]["DriverDataExportJob"];
                };
            };
        };
    };
    createDriverUpload: {
        parameters: {
            query?: never;
            header?: {
                "X-App-Version"?: string;
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DriverUploadRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["PresignedUpload"];
                };
            };
        };
    };
    register: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PushSubscriptionRequest"];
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
    delete: {
        parameters: {
            query?: {
                deviceId?: string;
            };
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
    submitBatch: {
        parameters: {
            query?: never;
            header?: {
                "X-App-Version"?: string;
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DriverEventsBatchRequest"];
            };
        };
        responses: {
            /** @description Kết quả xử lý từng sự kiện trong lô */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["DriverEventsBatchResponse"];
                };
            };
            /** @description Phiên bản ứng dụng cũ (vẫn xử lý lô và trả results + serverTime theo Đ-03) */
            426: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": unknown;
                };
            };
        };
    };
    reportUndeliverable: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UndeliverableEventsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["UndeliverableEventsResponse"];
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
    submitClientLogs: {
        parameters: {
            query?: never;
            header?: {
                "X-App-Version"?: string;
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DriverClientLogsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
        };
    };
    list_10: {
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
    create_10: {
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
    reject: {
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
                "application/json": components["schemas"]["DecideCorrectionBody"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionView"];
                };
            };
        };
    };
    approve: {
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
                "application/json": components["schemas"]["DecideCorrectionBody"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "*/*": components["schemas"]["CorrectionView"];
                };
            };
        };
    };
    list_11: {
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
    create_11: {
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
    list_12: {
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
    create_12: {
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
    list_13: {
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
    create_13: {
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
    list_14: {
        parameters: {
            query?: {
                status?: "OPEN" | "IN_PROGRESS" | "CLOSED";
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
                    "*/*": components["schemas"]["PageResultWorkItemView"];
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
    undeliveredEvent: {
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
                    "*/*": components["schemas"]["UndeliveredEventView"];
                };
            };
        };
    };
    waybill: {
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
                    "application/pdf": string;
                };
            };
        };
    };
    eligibleVehicles: {
        parameters: {
            query?: {
                trailerId?: string;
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
                    "*/*": components["schemas"]["EligibleVehicleView"][];
                };
            };
        };
    };
    eligibleDrivers: {
        parameters: {
            query?: {
                vehicleId?: string;
                trailerId?: string;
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
                    "*/*": components["schemas"]["EligibleDriverView"][];
                };
            };
        };
    };
    list_15: {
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
                    "*/*": components["schemas"]["FailedEventsView"];
                };
            };
        };
    };
    stream: {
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
                    "text/event-stream": components["schemas"]["SseEmitter"];
                };
            };
        };
    };
    listReopenRequests: {
        parameters: {
            query?: {
                status?: "PENDING" | "APPROVED" | "REJECTED";
                periodId?: string;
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
                    "*/*": components["schemas"]["PageResultReopenRequestView"];
                };
            };
        };
    };
    listPeriods: {
        parameters: {
            query?: {
                customerId?: string;
                status?: "OPEN" | "CLOSED" | "REOPEN_REQUESTED";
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
                    "*/*": components["schemas"]["PageResultPeriodView"];
                };
            };
        };
    };
    getVersions: {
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
                    "*/*": components["schemas"]["VersionSummaryView"][];
                };
            };
        };
    };
    diffVersions: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
                a: string;
                b: string;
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
                    "*/*": components["schemas"]["StatementVersionDiff"];
                };
            };
        };
    };
    readiness: {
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
                    "*/*": components["schemas"]["PeriodReadiness"];
                };
            };
        };
    };
    getPeriodLines: {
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
                    "*/*": components["schemas"]["PeriodLinesView"];
                };
            };
        };
    };
    exportPeriod: {
        parameters: {
            query?: {
                template?: string;
                format?: string;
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
                    "*/*": components["schemas"]["StatementExportJob"];
                };
            };
        };
    };
    listDiscrepancies: {
        parameters: {
            query?: {
                status?: "OPEN" | "RESOLVED" | "IGNORED";
                periodId?: string;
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
                    "*/*": components["schemas"]["PageResultDiscrepancyView"];
                };
            };
        };
    };
    listAwaitingPaperwork: {
        parameters: {
            query?: {
                customerId?: string;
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
                    "*/*": components["schemas"]["LineView"][];
                };
            };
        };
    };
    list_16: {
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
    shiftHours: {
        parameters: {
            query?: {
                from?: string;
                to?: string;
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
                    "*/*": components["schemas"]["ShiftHoursReport"];
                };
            };
        };
    };
    operations: {
        parameters: {
            query?: {
                from?: string;
                to?: string;
                groupBy?: "DAY" | "VEHICLE" | "DRIVER" | "CUSTOMER";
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
                    "*/*": components["schemas"]["OperationsReport"];
                };
            };
        };
    };
    exportReport: {
        parameters: {
            query?: {
                from?: string;
                to?: string;
                groupBy?: "DAY" | "VEHICLE" | "DRIVER" | "CUSTOMER";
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
                    "*/*": components["schemas"]["ReportExportJob"];
                };
            };
        };
    };
    kpis: {
        parameters: {
            query?: {
                from?: string;
                to?: string;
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
                    "*/*": components["schemas"]["KpiReport"];
                };
            };
        };
    };
    preview: {
        parameters: {
            query?: {
                days?: number;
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
                    "*/*": components["schemas"]["PreviewView"];
                };
            };
        };
    };
    list_17: {
        parameters: {
            query?: {
                status?: "NOT_REQUIRED" | "NOT_COLLECTED" | "COLLECTED_BY_DRIVER" | "RECEIVED_BY_OFFICE" | "RETURNED_TO_CUSTOMER";
                driverId?: string;
                customerId?: string;
                orderCode?: string;
                from?: string;
                to?: string;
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
                    "*/*": components["schemas"]["PageResultPaperworkView"];
                };
            };
        };
    };
    list_18: {
        parameters: {
            query: {
                orderId: string;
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
                    "*/*": components["schemas"]["OutboundMessageView"][];
                };
            };
        };
    };
    export: {
        parameters: {
            query?: {
                q?: string;
                status?: "UNASSIGNED" | "RESCHEDULED" | "ASSIGNED" | "PICKING_UP" | "IN_TRANSIT" | "PARTIALLY_DONE" | "FAILED" | "DONE_WITH_ISSUES" | "DONE" | "CANCELLED";
                customerId?: string;
                branchId?: string;
                fromDate?: string;
                toDate?: string;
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
                    "*/*": components["schemas"]["ExportOrdersView"];
                };
            };
        };
    };
    list_19: {
        parameters: {
            query?: {
                unreadOnly?: boolean;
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
                    "*/*": components["schemas"]["PageResultNotificationView"];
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
    list_20: {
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
                    "*/*": components["schemas"]["IntegrationView"][];
                };
            };
        };
    };
    search_1: {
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
    expiringDocuments: {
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
                    "*/*": components["schemas"]["ExpiringDocumentView"][];
                };
            };
        };
    };
    fleetMap: {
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
                    "*/*": components["schemas"]["VehiclePosition"][];
                };
            };
        };
    };
    get_12: {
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
                    "*/*": components["schemas"]["ExportJobView"];
                };
            };
        };
    };
    list_21: {
        parameters: {
            query?: {
                since?: string;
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
                    "*/*": components["schemas"]["DriverTripsPage"];
                };
            };
        };
    };
    get_13: {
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
                    "*/*": components["schemas"]["DriverTrip"];
                };
            };
        };
    };
    bootstrap: {
        parameters: {
            query?: never;
            header?: {
                "X-App-Version"?: string;
            };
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
                    "*/*": components["schemas"]["DriverBootstrapResponse"];
                };
            };
        };
    };
    get_14: {
        parameters: {
            query?: {
                date?: string;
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
                    "*/*": components["schemas"]["DispatchBoardView"];
                };
            };
        };
    };
    list_22: {
        parameters: {
            query?: {
                status?: "APPLIED" | "PENDING_APPROVAL" | "REJECTED";
                tripId?: string;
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
                    "*/*": components["schemas"]["PageResultCorrectionView"];
                };
            };
        };
    };
    search_2: {
        parameters: {
            query?: {
                entityType?: string;
                entityId?: string;
                actorUserId?: string;
                action?: string;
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
