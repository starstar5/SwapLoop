package com.swaploop.item;

import com.swaploop.common.*;
import java.security.Principal;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartHttpServletRequest;

@RestController
@RequestMapping("/api/items/{id}/images")
record ImageController(ItemImages images) {
    record ImageOrder(long rowVersion, java.util.List<String> imageIds) {}
    @PutMapping
    Api<?> reorder(Principal user,@PathVariable String id,@RequestBody ImageOrder body) {
        return Api.ok(images.arrange(Long.parseLong(user.getName()),ItemService.id(id),body.rowVersion(),body.imageIds(),null));
    }
    @DeleteMapping("/{imageId}")
    Api<?> delete(Principal user,@PathVariable String id,@PathVariable String imageId,@RequestParam long rowVersion) {
        return Api.ok(images.arrange(Long.parseLong(user.getName()),ItemService.id(id),rowVersion,null,ItemService.id(imageId)));
    }
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Api<ItemService.Item> upload(Principal user, @PathVariable String id, @RequestParam long rowVersion,
                                 MultipartHttpServletRequest request) {
        Problem.require(request.getMultiFileMap().size() == 1 && request.getFiles("file").size() == 1);
        return Api.ok(images.upload(Long.parseLong(user.getName()), ItemService.id(id),
                rowVersion, request.getFile("file")));
    }

    @GetMapping("/{imageId}")
    ResponseEntity<byte[]> read(Principal user, @PathVariable String id, @PathVariable String imageId) {
        var image = images.read(Long.parseLong(user.getName()), ItemService.id(id), ItemService.id(imageId));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(image.type())).body(image.bytes());
    }
}
