package com.convershop.ai.service;

import com.convershop.ai.dto.NoteCreateDTO;
import com.convershop.ai.dto.NoteUpdateDTO;
import com.convershop.ai.dto.Result;
import com.convershop.ai.entity.Note;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 笔记服务接口
 */
public interface INoteService extends IService<Note> {

    /** 查询笔记详情 */
    Result queryNoteById(Long id);

    /** 发布笔记 */
    Result publishNote(NoteCreateDTO dto);

    /** 点赞/取消点赞 */
    Result likeNote(Long noteId);

    /** 查询点赞用户列表 */
    Result queryNoteUserLikes(Long id);

    /** 关注feed流（滚动分页） */
    Result queryNoteOfFollow(Long max, Integer offset);

    /** 热门笔记 */
    Result queryHotNotes(Integer current);

    /** 用户笔记 */
    Result queryNotesByUser(Long userId, Integer current);

    /** 收藏切换 */
    Result bookmarkNote(Long noteId);

    /** 编辑笔记 */
    Result updateNote(Long id, NoteUpdateDTO dto);

    /** 删除笔记（软删除） */
    Result deleteNote(Long id);
}
