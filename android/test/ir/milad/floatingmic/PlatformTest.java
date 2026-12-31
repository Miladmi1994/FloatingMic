package ir.milad.floatingmic;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import org.json.*;

/** JVM tests with android.jar for type signatures and a local org.json JAR. */
public class PlatformTest {
    private static int passed;
    private static void check(boolean ok) {
        if(!ok) throw new AssertionError("Platform test " + (passed+1));
        passed++;
    }
    public static void main(String[] args) throws Exception {
        check(ThemePrefs.normalizeLang(null).equals("fa"));
        check(ThemePrefs.normalizeLang("en").equals("en"));
        check(ThemePrefs.normalizeLang("unknown").equals("fa"));
        check(ThemePrefs.clampOpacity(0)==20 && ThemePrefs.clampOpacity(108)==100);
        check(ThemePrefs.clampOpacity(45)==45);
        File dir=Files.createTempDirectory("fm-pack").toFile();
        File temp=new File(dir,"fixture");
        Files.write(temp.toPath(),new byte[]{1,2,3});
        String sha=LanguagePacks.digest(temp);
        LanguagePacks pack=new LanguagePacks(dir,"https://huggingface.co/",new JSONObject()
                .put("id","en").put("langs",new JSONArray().put("en")).put("size",3).put("sha256",sha));
        try {
            check(!pack.installed() && !pack.damaged());
            Files.move(temp.toPath(),pack.file.toPath());
            check(!pack.installed() && pack.verify(false) && pack.installed());
            long stamp=pack.file.lastModified();
            Files.write(pack.file.toPath(),new byte[]{1,2,4});
            Files.setLastModifiedTime(pack.file.toPath(),FileTime.fromMillis(stamp+2000));
            check(!pack.installed() && !pack.verify(false) && pack.damaged());
            try { pack.open();throw new AssertionError(); } catch(IOException e) {check(e.getMessage().contains("Download"));}
            check(pack.remove() && !pack.installed() && !pack.damaged());
        } finally {pack.file.delete();temp.delete();dir.delete();}
        JSONObject asset=new JSONObject().put("state","uploaded").put("size",44000000)
                .put("name","FloatingMic-3.8.apk").put("digest","sha256:"+sha)
                .put("browser_download_url","https://example.org/file");
        JSONObject release=new JSONObject().put("tag_name","v3.8").put("assets",new JSONArray().put(asset));
        ReleaseCheck good=new ReleaseCheck(release,"3.7",true);
        check(good.newer && good.hash.equals(sha));
        check(good.download.equals(ReleaseCheck.RELEASES+"/download/v3.8/FloatingMic-3.8.apk"));
        asset.put("digest","sha256:bad");
        check(new ReleaseCheck(release,"3.7",false).download==null);
        asset.put("digest","sha256:"+sha).put("state","pending");
        check(new ReleaseCheck(release,"3.7",false).download==null);
        asset.put("state","uploaded").put("size",1);
        check(new ReleaseCheck(release,"3.7",false).download==null);
        for(String flag:new String[]{"draft","prerelease"}) {
            release.put(flag,true);
            try { new ReleaseCheck(release,"3.7",false); throw new AssertionError(); }
            catch(IOException e) { check(true); }
            release.remove(flag);
        }
        System.out.println("PlatformTest: " + passed + " passed");
    }
}
