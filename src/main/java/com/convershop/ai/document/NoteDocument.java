package com.convershop.ai.document;

import com.convershop.ai.entity.Note;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.*;

import java.time.LocalDateTime;

/**
 * ES 笔记文档 —— 搜索索引的文档模型
 * <p>
 * 使用 IK 中文分词器（ik_smart）对标题和内容建立索引。
 * user 信息反范式化存入 ES，避免搜索时回查 DB。
 */
@Data
@NoArgsConstructor
@Document(indexName = "notes")
@Setting(settingPath = "elasticsearch/notes-settings.json")
public class NoteDocument {

    @Id
    private Long id;

    /** 标题：ik_smart 分词 + keyword 子字段（精确排序/聚合） */
    @MultiField(
            mainField = @Field(type = FieldType.Text, analyzer = "ik_smart", searchAnalyzer = "ik_smart"),
            otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword)
    )
    private String title;

    /** 正文：ik_smart 分词 */
    @Field(type = FieldType.Text, analyzer = "ik_smart", searchAnalyzer = "ik_smart")
    private String content;

    /** 图片 URL（逗号分隔），仅存储不搜索 */
    @Field(type = FieldType.Keyword, index = false)
    private String images;

    /** 话题标签（逗号分隔）：ik_smart 分词 + keyword 子字段 */
    @MultiField(
            mainField = @Field(type = FieldType.Text, analyzer = "ik_smart"),
            otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword)
    )
    private String topics;

    @Field(type = FieldType.Long)
    private Long categoryId;

    @Field(type = FieldType.Integer)
    private Integer liked;

    @Field(type = FieldType.Integer)
    private Integer comments;

    @Field(type = FieldType.Integer)
    private Integer views;

    /** 0=图文, 1=视频 */
    @Field(type = FieldType.Integer)
    private Integer type;

    /** 0=正常, 1=被举报, 2=禁止查看 */
    @Field(type = FieldType.Integer)
    private Integer status;

    @Field(type = FieldType.Keyword)
    private String location;

    // ── 反范式化的用户信息（存入 ES 避免搜索时 N+1 查 DB）──

    @Field(type = FieldType.Long)
    private Long userId;

    @Field(type = FieldType.Keyword)
    private String userName;

    @Field(type = FieldType.Keyword)
    private String userIcon;

    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second_millis)
    private LocalDateTime createTime;

    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second_millis)
    private LocalDateTime updateTime;

    /**
     * 从 Note 实体创建 NoteDocument（需额外提供 userName/userIcon）
     */
    public static NoteDocument from(Note note, String userName, String userIcon) {
        NoteDocument doc = new NoteDocument();
        BeanUtils.copyProperties(note, doc, "icon", "name", "isLike", "isBookmarked");
        doc.setUserName(userName);
        doc.setUserIcon(userIcon);
        return doc;
    }
}
