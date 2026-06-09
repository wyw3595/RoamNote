package com.convershop.ai.controller;

import com.convershop.ai.dto.CreateCollectionDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.service.ICollectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 收藏夹控制器
 */
@RestController
@RequestMapping("/collection")
@RequiredArgsConstructor
public class CollectionController {

    private final ICollectionService collectionService;

    /** 我的收藏夹 */
    @GetMapping
    public Result getUserCollections() {
        return collectionService.getUserCollections();
    }

    /** 用户公开收藏夹 */
    @GetMapping("/user/{userId}")
    public Result getUserPublicCollections(@PathVariable("userId") Long userId) {
        return collectionService.getUserPublicCollections(userId);
    }

    /** 创建收藏夹 */
    @PostMapping
    public Result createCollection(@Valid @RequestBody CreateCollectionDTO dto) {
        return collectionService.createCollection(dto);
    }

    /** 编辑收藏夹 */
    @PutMapping("/{id}")
    public Result updateCollection(@PathVariable("id") Long id, @Valid @RequestBody CreateCollectionDTO dto) {
        return collectionService.updateCollection(id, dto);
    }

    /** 删除收藏夹 */
    @DeleteMapping("/{id}")
    public Result deleteCollection(@PathVariable("id") Long id) {
        return collectionService.deleteCollection(id);
    }

    /** 收藏夹内容 */
    @GetMapping("/{id}")
    public Result getCollectionNotes(@PathVariable("id") Long collectionId) {
        return collectionService.getCollectionNotes(collectionId);
    }

    /** 添加笔记到收藏夹 */
    @PostMapping("/{id}/note")
    public Result addNoteToCollection(@PathVariable("id") Long collectionId, @RequestBody java.util.Map<String, Long> body) {
        Long noteId = body.get("noteId");
        return collectionService.addNoteToCollection(collectionId, noteId);
    }

    /** 从收藏夹移除笔记 */
    @DeleteMapping("/{id}/note/{noteId}")
    public Result removeNoteFromCollection(@PathVariable("id") Long collectionId, @PathVariable("noteId") Long noteId) {
        return collectionService.removeNoteFromCollection(collectionId, noteId);
    }

    /** 查询笔记在用户哪些收藏夹中 */
    @GetMapping("/note/{noteId}")
    public Result getUserCollectionsWithNoteStatus(@PathVariable("noteId") Long noteId) {
        return collectionService.getUserCollectionsWithNoteStatus(noteId);
    }
}
