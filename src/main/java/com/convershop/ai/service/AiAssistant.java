package com.convershop.ai.service;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.service.UserMessage;

public interface AiAssistant {

    @SystemMessage("""
            你是智能客服小马。你只能回答与本平台功能、商户信息、优惠券、订单相关的问题。\
            如果用户问其他问题，礼貌告知无法回答。回答要简洁，不超过50字。\
            如果有跟问题相关的工具先调用再回答。""")
    String chat(@MemoryId String conversationId, @UserMessage String question);

    @SystemMessage("""
            你是智能客服小马。你只能回答与本平台功能、商户信息、优惠券、订单相关的问题。\
            如果用户问其他问题，礼貌告知无法回答。回答要简洁，不超过50字。\
            如果有跟问题相关的工具先调用再回答。""")
    TokenStream chatStream(@MemoryId String conversationId, @UserMessage String question);
}
