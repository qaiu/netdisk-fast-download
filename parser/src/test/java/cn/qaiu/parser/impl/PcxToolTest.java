package cn.qaiu.parser.impl;

import cn.qaiu.entity.ShareLinkInfo;
import cn.qaiu.parser.ParserCreate;
import cn.qaiu.parser.clientlink.ClientLinkGeneratorFactory;
import cn.qaiu.parser.clientlink.ClientLinkType;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PcxToolTest {
    @Test
    public void recognizesNewResourceDetailsWithoutChangingTheShareUrl() {
        String objectId = "0123456789abcdef0123456789abcdef";
        String url = "https://pan-yz.cldisk.com/v2/external/resourceDetail.html?appid=test&objectId="
                + objectId + "&signature=a%2Bb";
        ShareLinkInfo share = ParserCreate.fromShareUrl(url).getShareLinkInfo();
        assertEquals("pcx", share.getType());
        assertEquals(objectId, share.getShareKey());
        assertEquals(url, share.getShareUrl());
    }

    @Test
    public void downloadHeadersUseTheShareOriginWithoutQueryParameters() {
        for (String host : new String[]{"pan-yz.chaoxing.com", "pan-yz.cldisk.com"}) {
            String origin = "https://" + host + "/";
            ShareLinkInfo share = ParserCreate.fromShareUrl(origin + "external/m/file/123?appId=1000")
                    .getShareLinkInfo();
            Map<String, String> headers = PcxTool.downloadHeaders(share.getShareUrl());
            assertEquals(Map.of("Referer", origin), headers);

            share.getOtherParam().put("downloadUrl", "https://d0.cldisk.com/download/sample?fn=notes.txt");
            share.getOtherParam().put("downloadHeaders", headers);
            String aria2 = ClientLinkGeneratorFactory.generateAll(share).get(ClientLinkType.ARIA2);
            assertTrue(aria2.contains("--header=\"Referer: " + origin + "\""));
        }
    }

    @Test
    public void unrelatedHostsDoNotProduceAChaoxingReferer() {
        assertTrue(PcxTool.downloadHeaders("https://pan-yz.chaoxing.com.example.org/external/m/file/123").isEmpty());
    }
}
