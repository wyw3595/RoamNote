package com.convershop.ai.service;

import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Notification;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 通知服务接口
 */
public interface INotificationService extends IService<Notification> {

    /** 当前用户通知列表（分页） */
    Result listNotifications(int page, int size);

    /** 未读数量 */
    Result unreadCount();

    /** 标记已读 */
    Result markRead(Long id);

    /** 全部已读 */
    Result markAllRead();

    /** 删除通知 */
    Result deleteNotification(Long id);
}
