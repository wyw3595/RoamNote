package com.convershop.ai.controller;


import com.convershop.ai.dto.Result;
import com.convershop.ai.service.IFollowService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 */
@RestController
@RequestMapping("/follow")
@RequiredArgsConstructor
public class FollowController {

    private final IFollowService followService;

    @PutMapping("/{id}/{isFollow}")
    public Result follow(@PathVariable("id") Long id , @PathVariable("isFollow") Boolean isFollow){
        return followService.follow(id,isFollow);
    }

    @GetMapping("/or/not/{id}")
    public Result isFollow(@PathVariable("id") Long id){
        return followService.isFollow(id);
    }
    @GetMapping("/common/{id}")
    public Result common(@PathVariable("id") Long id){
        return followService.common(id);
    }

    /** 推荐关注 */
    @GetMapping("/suggest")
    public Result suggest(@RequestParam(value = "limit", defaultValue = "10") Integer limit) {
        return followService.suggest(limit);
    }

}
