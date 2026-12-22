package com.pandora.notification.dto;

import com.pandora.notification.common.PagedResponse;

import java.util.List;

public record InboxResponse(
        List<NotificationResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        long unreadCount
) {
    public static InboxResponse of(PagedResponse<NotificationResponse> paged, long unreadCount) {
        return new InboxResponse(
                paged.items(),
                paged.page(),
                paged.size(),
                paged.totalElements(),
                paged.totalPages(),
                unreadCount
        );
    }
}
