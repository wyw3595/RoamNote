package com.convershop.ai.controller;

import com.convershop.ai.dto.Result;
import com.convershop.ai.service.INotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 通知控制器
 */
@RestController
@RequestMapping("/notification")
@RequiredArgsConstructor
public class NotificationController {

    private final INotificationService notificationService;

    /** 通知列表 */
    @GetMapping
    public Result listNotifications(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return notificationService.listNotifications(page, size);
    }

    /** 未读数量 */
    @GetMapping("/unread-count")
    public Result unreadCount() {
        return notificationService.unreadCount();
    }

    /** 标记已读 */
    @PutMapping("/{id}/read")
    public Result markRead(@PathVariable("id") Long id) {
        return notificationService.markRead(id);
    }

    /** 全部已读 */
    @PutMapping("/read-all")
    public Result markAllRead() {
        return notificationService.markAllRead();
    }

    /** 删除通知 */
    @DeleteMapping("/{id}")
    public Result deleteNotification(@PathVariable("id") Long id) {
        return notificationService.deleteNotification(id);
    }
}
