package com.convershop.ai.service;

import com.convershop.ai.dto.CreateCollectionDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.UserCollection;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 收藏夹服务接口
 */
public interface ICollectionService extends IService<UserCollection> {

    /** 当前用户的收藏夹列表 */
    Result getUserCollections();

    /** 指定用户的公开收藏夹列表 */
    Result getUserPublicCollections(Long userId);

    /** 创建收藏夹 */
    Result createCollection(CreateCollectionDTO dto);

    /** 编辑收藏夹 */
    Result updateCollection(Long id, CreateCollectionDTO dto);

    /** 删除收藏夹 */
    Result deleteCollection(Long id);

    /** 收藏夹内容 */
    Result getCollectionNotes(Long collectionId);

    /** 收藏笔记 */
    Result addNoteToCollection(Long collectionId, Long noteId);

    /** 取消收藏 */
    Result removeNoteFromCollection(Long collectionId, Long noteId);

    /** 获取或创建默认收藏夹，返回收藏夹 ID */
    Long getOrCreateDefaultCollection(Long userId);

    /** 查询笔记在用户的哪些收藏夹中，返回含标记的收藏夹列表 */
    Result getUserCollectionsWithNoteStatus(Long noteId);
}
