package com.convershop.ai.controller;

import com.convershop.ai.annotation.RateLimit;
import com.convershop.ai.service.AiAssistant;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;

@CrossOrigin(origins = "*")
@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class AiChatClient {

    private final AiAssistant aiAssistant;

    @GetMapping("/chat")
    public String chat(@RequestParam String question) {
        return aiAssistant.chat("default", question);
    }

    @RateLimit(key = "ai:chat", rate = 3, interval = 60, message = "AI 正在忙，请 1 分钟后重试")
    @GetMapping(value = "/chat/stream", produces = "text/event-stream")
    public Flux<String> chatStream(@RequestParam String question) {
        return Flux.create(sink -> {
            aiAssistant.chatStream("default", question)
                    .onPartialResponse(sink::next)
                    .onCompleteResponse(response -> sink.complete())
                    .onError(sink::error)
                    .start();
        }, FluxSink.OverflowStrategy.BUFFER);
    }
}
