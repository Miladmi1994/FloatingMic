package ir.milad.floatingmic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Replaces spoken Persian transliterations of domain-specific English terms
 * with their standard English spelling (e.g. «کامیت» -> "commit", «پوش» -> "push",
 * «فیگما» -> "Figma", «سئو» -> "SEO", «ام‌آرآی» -> "MRI").
 *
 * Ordinary loanwords that are natural in Persian («کنسل», «اوکی», «تلفن») are
 * intentionally omitted so Persian prose stays natural. Users can add custom
 * mappings ("فارسی=English") or exclude built-in ones ("-فارسی").
 *
 * Pure Java (no Android imports) so it is JVM-tested in LogicTest.
 */
final class EnglishTerms {

    private EnglishTerms() {}

    private static int maxBuiltin = 1;
    private static final Set<String> FORMS = new HashSet<>();
    private static final String[] SUFFIXES = {"هایتان","هایشان","هاشون","هامون","هاتون","هایم","هایت","هایش","هایی","هاش","هام","هات","های","ها"};
    static final Map<String, String> BUILTIN = buildBuiltin();

    private static Map<String, String> buildBuiltin() {
        Map<String, String> m = new LinkedHashMap<>();
        put(m, "کامیت", "commit");
        put(m, "پوش", "push");
        put(m, "مرج", "merge");
        put(m, "ریبیس", "rebase");
        put(m, "برنچ", "branch");
        put(m, "برانچ", "branch");
        put(m, "چک اوت", "checkout");
        put(m, "استش", "stash");
        put(m, "ستش", "stash");
        put(m, "پول ریکوئست", "pull request");
        put(m, "پول ریکوست", "pull request");
        put(m, "پول ریکوئس", "pull request");
        put(m, "پل ریکوست", "pull request");
        put(m, "کد ریویو", "code review");
        put(m, "ریپو", "repo");
        put(m, "ریپازیتوری", "repository");
        put(m, "ریپوزیتوری", "repository");
        put(m, "ریپوزیتری", "repository");
        put(m, "رپوزیتوری", "repository");
        put(m, "گیت", "Git");
        put(m, "گیت هاب", "GitHub");
        put(m, "گیت هب", "GitHub");
        put(m, "گیت هاپ", "GitHub");
        put(m, "گیتهاب", "GitHub");
        put(m, "دیباگ", "debug");
        put(m, "دی باگ", "debug");
        put(m, "دیپلوی", "deploy");
        put(m, "دپلوی", "deploy");
        put(m, "دیپلای", "deploy");
        put(m, "دیپلویمنت", "deployment");
        put(m, "ریلیز", "release");
        put(m, "ریلیس", "release");
        put(m, "رلیز", "release");
        put(m, "ریفاکتور", "refactor");
        put(m, "ریفکتور", "refactor");
        put(m, "ای پی ای", "API");
        put(m, "ا پی ای", "API");
        put(m, "ایپی ای", "API");
        put(m, "اس دی کی", "SDK");
        put(m, "اندپوینت", "endpoint");
        put(m, "اند پوینت", "endpoint");
        put(m, "وب هوک", "webhook");
        put(m, "وب سوکت", "WebSocket");
        put(m, "بک اند", "backend");
        put(m, "فرانت اند", "frontend");
        put(m, "فرونت اند", "frontend");
        put(m, "فول استک", "full-stack");
        put(m, "دیتابیس", "database");
        put(m, "دیتا بیس", "database");
        put(m, "کوئری", "query");
        put(m, "کویری", "query");
        put(m, "اسکیما", "schema");
        put(m, "مایگریشن", "migration");
        put(m, "داکر", "Docker");
        put(m, "کوبرنتیز", "Kubernetes");
        put(m, "کوبرنتیس", "Kubernetes");
        put(m, "کیوبرنتیز", "Kubernetes");
        put(m, "کیوبرنتیس", "Kubernetes");
        put(m, "کانتینر", "container");
        put(m, "میکروسرویس", "microservice");
        put(m, "دواپس", "DevOps");
        put(m, "دو اپس", "DevOps");
        put(m, "دوو اپس", "DevOps");
        put(m, "سی ای سی دی", "CI/CD");
        put(m, "پایپ لاین", "pipeline");
        put(m, "پایتون", "Python");
        put(m, "جاوااسکریپت", "JavaScript");
        put(m, "جاوا اسکریپت", "JavaScript");
        put(m, "جاوا اسکریپ", "JavaScript");
        put(m, "جاوا سکریپت", "JavaScript");
        put(m, "تایپ اسکریپت", "TypeScript");
        put(m, "تایپ سکریپت", "TypeScript");
        put(m, "ری اکت", "React");
        put(m, "ریکت", "React");
        put(m, "نکست جی اس", "Next.js");
        put(m, "نودجی اس", "Node.js");
        put(m, "نود جی اس", "Node.js");
        put(m, "نود جیاس", "Node.js");
        put(m, "انگولار", "Angular");
        put(m, "فلاتر", "Flutter");
        put(m, "کاتلین", "Kotlin");
        put(m, "کوتلین", "Kotlin");
        put(m, "سوییفت", "Swift");
        put(m, "سوئیفت", "Swift");
        put(m, "سویفت", "Swift");
        put(m, "لاراول", "Laravel");
        put(m, "جنگو", "Django");
        put(m, "اس کیو ال", "SQL");
        put(m, "پستگرس", "PostgreSQL");
        put(m, "پستگرس کیو ال", "PostgreSQL");
        put(m, "پست گر اس کیو ال", "PostgreSQL");
        put(m, "پستگر اس کیو ال", "PostgreSQL");
        put(m, "مانگودی بی", "MongoDB");
        put(m, "مونگو دی بی", "MongoDB");
        put(m, "مانگو دی بی", "MongoDB");
        put(m, "ردیس", "Redis");
        put(m, "انجین ایکس", "Nginx");
        put(m, "لینوکس", "Linux");
        put(m, "اوبونتو", "Ubuntu");
        put(m, "وی اس کد", "VS Code");
        put(m, "وی اس کود", "VS Code");
        put(m, "ویژوال استودیو کد", "VS Code");
        put(m, "ویژوال استودیو کود", "VS Code");
        put(m, "اندروید استودیو", "Android Studio");
        put(m, "اکس کد", "Xcode");
        put(m, "فایربیس", "Firebase");
        put(m, "ای دبلیو اس", "AWS");
        put(m, "اژور", "Azure");
        put(m, "جیسون", "JSON");
        put(m, "جی سون", "JSON");
        put(m, "جی سان", "JSON");
        put(m, "جی اس او ان", "JSON");
        put(m, "جیسن", "JSON");
        put(m, "ایکس ام ال", "XML");
        put(m, "اچ تی ام ال", "HTML");
        put(m, "سی اس اس", "CSS");
        put(m, "اس وی جی", "SVG");
        put(m, "پی دی اف", "PDF");
        put(m, "اس اس اچ", "SSH");
        put(m, "اس اس ال", "SSL");
        put(m, "دی ان اس", "DNS");
        put(m, "وی پی ان", "VPN");
        put(m, "فایروال", "firewall");
        put(m, "پرامپت", "prompt");
        put(m, "پرومپت", "prompt");
        put(m, "پرامت", "prompt");
        put(m, "چت جی پی تی", "ChatGPT");
        put(m, "چت جیپیتی", "ChatGPT");
        put(m, "جمنای", "Gemini");
        put(m, "جمینای", "Gemini");
        put(m, "جمینی", "Gemini");
        put(m, "یونیت تست", "unit test");
        put(m, "باگ", "bug");
        put(m, "هات فیکس", "hotfix");
        put(m, "تایم اوت", "timeout");
        put(m, "فیگما", "Figma");
        put(m, "فتوشاپ", "Photoshop");
        put(m, "ایلاستریتور", "Illustrator");
        put(m, "پریمیر", "Premiere");
        put(m, "افتر افکت", "After Effects");
        put(m, "افترافکت", "After Effects");
        put(m, "افتر افکتس", "After Effects");
        put(m, "بلندر", "Blender");
        put(m, "اتوکد", "AutoCAD");
        put(m, "اتو کد", "AutoCAD");
        put(m, "تری دی مکس", "3ds Max");
        put(m, "یوای", "UI");
        put(m, "یو ای", "UI");
        put(m, "یوایکس", "UX");
        put(m, "یو ایکس", "UX");
        put(m, "یو اکس", "UX");
        put(m, "وایرفریم", "wireframe");
        put(m, "وایر فریم", "wireframe");
        put(m, "پروتوتایپ", "prototype");
        put(m, "پروتو تایپ", "prototype");
        put(m, "دیزاین سیستم", "design system");
        put(m, "موکاپ", "mockup");
        put(m, "ماک اپ", "mockup");
        put(m, "موک اپ", "mockup");
        put(m, "تایپوگرافی", "typography");
        put(m, "برندبوک", "brandbook");
        put(m, "رندر", "render");
        put(m, "سئو", "SEO");
        put(m, "اس ای او", "SEO");
        put(m, "سی ارام", "CRM");
        put(m, "سی ار ام", "CRM");
        put(m, "ای ارپی", "ERP");
        put(m, "ای ار پی", "ERP");
        put(m, "کی پی ای", "KPI");
        put(m, "اوکی ار", "OKR");
        put(m, "اراوای", "ROI");
        put(m, "ار او ای", "ROI");
        put(m, "بی توبی", "B2B");
        put(m, "بی تو بی", "B2B");
        put(m, "بی ۲ بی", "B2B");
        put(m, "بی توسی", "B2C");
        put(m, "بی تو سی", "B2C");
        put(m, "بی ۲ سی", "B2C");
        put(m, "ام وی پی", "MVP");
        put(m, "اسپرینت", "sprint");
        put(m, "اسکرام", "Scrum");
        put(m, "کانبان", "Kanban");
        put(m, "بک لاگ", "backlog");
        put(m, "رودمپ", "roadmap");
        put(m, "پیچ دک", "pitch deck");
        put(m, "لندینگ پیج", "landing page");
        put(m, "ایمیل مارکتینگ", "email marketing");
        put(m, "کانتنت مارکتینگ", "content marketing");
        put(m, "گوگل ادز", "Google Ads");
        put(m, "گوگل انالیتیکس", "Google Analytics");
        put(m, "گوگل انالیتیکز", "Google Analytics");
        put(m, "اکسل", "Excel");
        put(m, "پاورپوینت", "PowerPoint");
        put(m, "نوشن", "Notion");
        put(m, "ترلو", "Trello");
        put(m, "جیرا", "Jira");
        put(m, "اسلک", "Slack");
        put(m, "دیسکورد", "Discord");
        put(m, "لینکدین", "LinkedIn");
        put(m, "بیت کوین", "Bitcoin");
        put(m, "اتریوم", "Ethereum");
        put(m, "تتر", "Tether");
        put(m, "بلاک چین", "blockchain");
        put(m, "فارکس", "Forex");
        put(m, "ام ارای", "MRI");
        put(m, "ام ار ای", "MRI");
        put(m, "سی تی اسکن", "CT scan");
        put(m, "سیتی اسکن", "CT scan");
        put(m, "ای سی جی", "ECG");
        put(m, "دی ان ای", "DNA");
        put(m, "اران ای", "RNA");
        put(m, "ار ان ای", "RNA");
        put(m, "پی سی ار", "PCR");
        put(m, "ای سی یو", "ICU");
        put(m, "سی سی یو", "CCU");
        put(m, "متلب", "MATLAB");
        put(m, "سالیدورکس", "SolidWorks");
        put(m, "سالید ورکس", "SolidWorks");
        put(m, "اردوینو", "Arduino");
        put(m, "رزبری پای", "Raspberry Pi");
        put(m, "ای او تی", "IoT");
        put(m, "پی ال سی", "PLC");
        put(m, "گیت هاب اکشنز", "GitHub Actions");
        put(m, "گیت هاب اکشن", "GitHub Actions");
        put(m, "گیتهاب اکشنز", "GitHub Actions");
        put(m, "گیت هاب کوپایلوت", "GitHub Copilot");
        put(m, "گیت هاب کو پایلوت", "GitHub Copilot");
        put(m, "مرج ریکوست", "merge request");
        put(m, "مرج ریکوئست", "merge request");
        put(m, "کامیت و پیش", "commit و push");
        put(m, "کامیت و پش", "commit و push");
        put(m, "چری پیک", "cherry-pick");
        put(m, "فورک", "fork");
        put(m, "ریورت", "revert");
        put(m, "رول بک", "rollback");
        put(m, "چنج لاگ", "changelog");
        put(m, "رید می", "README");
        put(m, "ایشو", "issue");
        put(m, "پی ار", "PR");
        put(m, "سی ال ای", "CLI");
        put(m, "جی یو ای", "GUI");
        put(m, "ای دی ای", "IDE");
        put(m, "ویژوال استودیو", "Visual Studio");
        put(m, "اینتلی جی ایدیا", "IntelliJ IDEA");
        put(m, "پای چارم", "PyCharm");
        put(m, "وب استورم", "WebStorm");
        put(m, "کرسر", "Cursor");
        put(m, "کرسور", "Cursor");
        put(m, "اوپن کد", "OpenCode");
        put(m, "اوپن کود", "OpenCode");
        put(m, "اوپن چمبر", "OpenChamber");
        put(m, "اوپن چیمبر", "OpenChamber");
        put(m, "فلوتینگ مایک", "FloatingMic");
        put(m, "فلوتینگ میک", "FloatingMic");
        put(m, "بیلد", "build");
        put(m, "پابلیش", "publish");
        put(m, "دیباگر", "debugger");
        put(m, "بریک پوینت", "breakpoint");
        put(m, "باگ فیکس", "bug fix");
        put(m, "ریفکتورینگ", "refactoring");
        put(m, "ریفاکتورینگ", "refactoring");
        put(m, "فیچر", "feature");
        put(m, "فیچر فلگ", "feature flag");
        put(m, "ورژن", "version");
        put(m, "اپدیت", "update");
        put(m, "اپگرید", "upgrade");
        put(m, "داون گرید", "downgrade");
        put(m, "پلاگین", "plugin");
        put(m, "پلاگ این", "plugin");
        put(m, "اکستنشن", "extension");
        put(m, "دیپندنسی", "dependency");
        put(m, "دپندنسی", "dependency");
        put(m, "پکیج منیجر", "package manager");
        put(m, "پکیج", "package");
        put(m, "فریم ورک", "framework");
        put(m, "لایبرری", "library");
        put(m, "لایبراری", "library");
        put(m, "سورس کد", "source code");
        put(m, "اسنیپت", "snippet");
        put(m, "بویلر پلیت", "boilerplate");
        put(m, "ران تایم", "runtime");
        put(m, "کامپایلر", "compiler");
        put(m, "کامپایل", "compile");
        put(m, "پاور شل", "PowerShell");
        put(m, "کامند پرامپت", "Command Prompt");
        put(m, "اسکریپت", "script");
        put(m, "راست لنگ", "Rust");
        put(m, "راست لنگویج", "Rust");
        put(m, "رست لنگ", "Rust");
        put(m, "زبان راست", "زبان Rust");
        put(m, "زبان رست", "زبان Rust");
        put(m, "نسخه راست", "نسخه Rust");
        put(m, "نسخه رست", "نسخه Rust");
        put(m, "کارگو", "Cargo");
        put(m, "جاوا", "Java");
        put(m, "ری اکت نیتیو", "React Native");
        put(m, "ریکت نیتیو", "React Native");
        put(m, "ویو جی اس", "Vue.js");
        put(m, "ناکست جی اس", "Nuxt.js");
        put(m, "نوکست جی اس", "Nuxt.js");
        put(m, "اکسپرس جی اس", "Express.js");
        put(m, "نست جی اس", "NestJS");
        put(m, "تیل ویند سی اس اس", "Tailwind CSS");
        put(m, "تیل ویند", "Tailwind");
        put(m, "بوت استرپ", "Bootstrap");
        put(m, "ریداکس", "Redux");
        put(m, "گراف کیو ال", "GraphQL");
        put(m, "رست ای پی ای", "REST API");
        put(m, "رست فول", "RESTful");
        put(m, "پست من", "Postman");
        put(m, "سواگر", "Swagger");
        put(m, "سوگر", "Swagger");
        put(m, "فست ای پی ای", "FastAPI");
        put(m, "فلسک", "Flask");
        put(m, "اسپرینگ بوت", "Spring Boot");
        put(m, "پی اچ پی", "PHP");
        put(m, "گو لنگ", "Golang");
        put(m, "سی پلاس پلاس", "C++");
        put(m, "سی شارپ", "C#");
        put(m, "دات نت", ".NET");
        put(m, "ای اس پی دات نت", "ASP.NET");
        put(m, "روبی ان ریلز", "Ruby on Rails");
        put(m, "گریدل", "Gradle");
        put(m, "گرادل", "Gradle");
        put(m, "ان پی ام", "npm");
        put(m, "پی ان پی ام", "pnpm");
        put(m, "نام پای", "NumPy");
        put(m, "نم پای", "NumPy");
        put(m, "پانداس", "pandas");
        put(m, "تنسر فلو", "TensorFlow");
        put(m, "تنسور فلو", "TensorFlow");
        put(m, "پای تورچ", "PyTorch");
        put(m, "پای ترچ", "PyTorch");
        put(m, "سایکیت لرن", "scikit-learn");
        put(m, "وب اسمبلی", "WebAssembly");
        put(m, "وازم", "WASM");
        put(m, "وب ویو", "WebView");
        put(m, "وب ویو دو", "WebView2");
        put(m, "وب ویو ۲", "WebView2");
        put(m, "وب ویو 2", "WebView2");
        put(m, "اندروید", "Android");
        put(m, "ویندوز", "Windows");
        put(m, "ویندوز یازده", "Windows 11");
        put(m, "ویندوز ۱۱", "Windows 11");
        put(m, "ویندوز 11", "Windows 11");
        put(m, "ویندوز ده", "Windows 10");
        put(m, "ویندوز ۱۰", "Windows 10");
        put(m, "ویندوز 10", "Windows 10");
        put(m, "ای او اس", "iOS");
        put(m, "ای پی کی", "APK");
        put(m, "ا پی کا", "APK");
        put(m, "ای ای بی", "AAB");
        put(m, "ای ایکس ای", "EXE");
        put(m, "دی ال ال", "DLL");
        put(m, "یمل", "YAML");
        put(m, "یامل", "YAML");
        put(m, "سی اس وی", "CSV");
        put(m, "یو تی اف هشت", "UTF-8");
        put(m, "یو تی اف ۸", "UTF-8");
        put(m, "یو تی اف 8", "UTF-8");
        put(m, "یونیکد", "Unicode");
        put(m, "یونی کد", "Unicode");
        put(m, "رجکس", "regex");
        put(m, "ریجکس", "regex");
        put(m, "فانکشن", "function");
        put(m, "کال بک", "callback");
        put(m, "ای سینک", "async");
        put(m, "اسینک", "async");
        put(m, "میدل ور", "middleware");
        put(m, "میدل ویر", "middleware");
        put(m, "اکسپشن", "exception");
        put(m, "استک تریس", "stack trace");
        put(m, "نال پوینتر", "null pointer");
        put(m, "مموری لیک", "memory leak");
        put(m, "دد لاک", "deadlock");
        put(m, "ریس کاندیشن", "race condition");
        put(m, "مولتی تردینگ", "multithreading");
        put(m, "ابجکت اورینتد", "object-oriented");
        put(m, "او او پی", "OOP");
        put(m, "دیزاین پترن", "design pattern");
        put(m, "کلین کد", "clean code");
        put(m, "کلین ارکیتکچر", "clean architecture");
        put(m, "اینتگریشن تست", "integration test");
        put(m, "انتگریشن تست", "integration test");
        put(m, "اند تو اند تست", "end-to-end test");
        put(m, "کیو ای", "QA");
        put(m, "تست کیس", "test case");
        put(m, "کد کاوریج", "code coverage");
        put(m, "ماک سرور", "mock server");
        put(m, "پلی رایت", "Playwright");
        put(m, "ای پی ای کی", "API key");
        put(m, "ای پی ای گیت وی", "API gateway");
        put(m, "ریکوست", "request");
        put(m, "ریکوئست", "request");
        put(m, "ریسپانس", "response");
        put(m, "رسپانس", "response");
        put(m, "پی لود", "payload");
        put(m, "استاتوس کد", "status code");
        put(m, "استتوس کد", "status code");
        put(m, "اکسس توکن", "access token");
        put(m, "رفرش توکن", "refresh token");
        put(m, "ریفرش توکن", "refresh token");
        put(m, "جی دبلیو تی", "JWT");
        put(m, "او اث", "OAuth");
        put(m, "او ات", "OAuth");
        put(m, "اس اس او", "SSO");
        put(m, "او تی پی", "OTP");
        put(m, "تو اف ای", "2FA");
        put(m, "دو اف ای", "2FA");
        put(m, "کپچا", "CAPTCHA");
        put(m, "اچ تی تی پی اس", "HTTPS");
        put(m, "اچ تی تی پی", "HTTP");
        put(m, "یو ار ال", "URL");
        put(m, "یو ار ای", "URI");
        put(m, "ای پی", "IP");
        put(m, "ای پی وی فور", "IPv4");
        put(m, "ای پی ورژن چهار", "IPv4");
        put(m, "ای پی وی سیکس", "IPv6");
        put(m, "ای پی ورژن شش", "IPv6");
        put(m, "تی سی پی", "TCP");
        put(m, "یو دی پی", "UDP");
        put(m, "تی ال اس", "TLS");
        put(m, "اف تی پی", "FTP");
        put(m, "اس اف تی پی", "SFTP");
        put(m, "سی دی ان", "CDN");
        put(m, "وی پی اس", "VPS");
        put(m, "وای فای", "Wi-Fi");
        put(m, "بلوتوث", "Bluetooth");
        put(m, "هات اسپات", "hotspot");
        put(m, "پروکسی", "proxy");
        put(m, "پراکسی", "proxy");
        put(m, "ریورس پروکسی", "reverse proxy");
        put(m, "لود بالانسر", "load balancer");
        put(m, "ریت لیمیت", "rate limit");
        put(m, "بند ویدث", "bandwidth");
        put(m, "لیتنسی", "latency");
        put(m, "لتنسی", "latency");
        put(m, "اپ تایم", "uptime");
        put(m, "داون تایم", "downtime");
        put(m, "کلاد فلر", "Cloudflare");
        put(m, "کلاود فلر", "Cloudflare");
        put(m, "کلود فلر", "Cloudflare");
        put(m, "گوگل کلاد", "Google Cloud");
        put(m, "گوگل کلاود", "Google Cloud");
        put(m, "امازون وب سرویسز", "Amazon Web Services");
        put(m, "مایکروسافت اژور", "Microsoft Azure");
        put(m, "مایکروسافت ازور", "Microsoft Azure");
        put(m, "داکر کامپوز", "Docker Compose");
        put(m, "داکر فایل", "Dockerfile");
        put(m, "ترا فرم", "Terraform");
        put(m, "انسیبل", "Ansible");
        put(m, "جنکینز", "Jenkins");
        put(m, "جنکینس", "Jenkins");
        put(m, "گرافانا", "Grafana");
        put(m, "کیبانا", "Kibana");
        put(m, "الستیک سرچ", "Elasticsearch");
        put(m, "الاستیک سرچ", "Elasticsearch");
        put(m, "ربیت ام کیو", "RabbitMQ");
        put(m, "رابیت ام کیو", "RabbitMQ");
        put(m, "سرور لس", "serverless");
        put(m, "اس کیو ال سرور", "SQL Server");
        put(m, "سیکوئل سرور", "SQL Server");
        put(m, "مای اس کیو ال", "MySQL");
        put(m, "مای سیکوئل", "MySQL");
        put(m, "اس کیو ال لایت", "SQLite");
        put(m, "سیکوئل لایت", "SQLite");
        put(m, "نو اس کیو ال", "NoSQL");
        put(m, "ماریا دی بی", "MariaDB");
        put(m, "سوپا بیس", "Supabase");
        put(m, "او ار ام", "ORM");
        put(m, "پرایمری کی", "primary key");
        put(m, "فارن کی", "foreign key");
        put(m, "دیتا ورهاوس", "data warehouse");
        put(m, "دیتا ور هاوس", "data warehouse");
        put(m, "دیتا لیک", "data lake");
        put(m, "ای تی ال", "ETL");
        put(m, "پاور بی ای", "Power BI");
        put(m, "بیگ دیتا", "big data");
        put(m, "دیتا ساینس", "data science");
        put(m, "دیتا ساینتیست", "data scientist");
        put(m, "دیتا ماینینگ", "data mining");
        put(m, "انالیتیکس", "analytics");
        put(m, "ام ال", "ML");
        put(m, "ال ال ام", "LLM");
        put(m, "ان ال پی", "NLP");
        put(m, "ای اس ار", "ASR");
        put(m, "تی تی اس", "TTS");
        put(m, "اس تی تی", "STT");
        put(m, "او سی ار", "OCR");
        put(m, "جی پی تی", "GPT");
        put(m, "اوپن ای ای", "OpenAI");
        put(m, "کلود کد", "Claude Code");
        put(m, "کلاود کد", "Claude Code");
        put(m, "انتروپیک", "Anthropic");
        put(m, "دیپ سیک", "DeepSeek");
        put(m, "کو پایلوت", "Copilot");
        put(m, "کوپایلوت", "Copilot");
        put(m, "کدکس", "Codex");
        put(m, "کودکس", "Codex");
        put(m, "هاگینگ فیس", "Hugging Face");
        put(m, "هاگین فیس", "Hugging Face");
        put(m, "استیبل دیفیوژن", "Stable Diffusion");
        put(m, "مید جورنی", "Midjourney");
        put(m, "ویسپر", "Whisper");
        put(m, "تاینی ای اس ار", "TinyASR");
        put(m, "ماشین لرنینگ", "machine learning");
        put(m, "مشین لرنینگ", "machine learning");
        put(m, "دیپ لرنینگ", "deep learning");
        put(m, "نورال نتورک", "neural network");
        put(m, "نیورال نتورک", "neural network");
        put(m, "کامپیوتر ویژن", "computer vision");
        put(m, "رینفورسمنت لرنینگ", "reinforcement learning");
        put(m, "فاین تیونینگ", "fine-tuning");
        put(m, "فاین تونینگ", "fine-tuning");
        put(m, "امبدینگ", "embedding");
        put(m, "ایمبدینگ", "embedding");
        put(m, "وکتور دیتابیس", "vector database");
        put(m, "پرامپت انجینیرینگ", "prompt engineering");
        put(m, "پرومپت انجینیرینگ", "prompt engineering");
        put(m, "کانتکست ویندو", "context window");
        put(m, "توکنایزر", "tokenizer");
        put(m, "چت بات", "chatbot");
        put(m, "چت بوت", "chatbot");
        put(m, "ام سی پی", "MCP");
        put(m, "اسپیچ تو تکست", "speech to text");
        put(m, "تکست تو اسپیچ", "text to speech");
        put(m, "نویز کنسلیشن", "noise cancellation");
        put(m, "ویس اور", "voice over");
        put(m, "یو ای یو ایکس", "UI/UX");
        put(m, "یو ای و یو ایکس", "UI/UX");
        put(m, "یوزر اینترفیس", "user interface");
        put(m, "یوزر اکسپرینس", "user experience");
        put(m, "چت باکس", "chat box");
        put(m, "تکست باکس", "text box");
        put(m, "تکست فیلد", "text field");
        put(m, "اینپوت فیلد", "input field");
        put(m, "چک باکس", "checkbox");
        put(m, "دراپ داون", "dropdown");
        put(m, "تول تیپ", "tooltip");
        put(m, "تول بار", "toolbar");
        put(m, "ساید بار", "sidebar");
        put(m, "پاپ اپ", "popup");
        put(m, "ویجت", "widget");
        put(m, "شورت کات", "shortcut");
        put(m, "هات کی", "hotkey");
        put(m, "درگ اند دراپ", "drag and drop");
        put(m, "درگ و دراپ", "drag and drop");
        put(m, "دارک مود", "dark mode");
        put(m, "لایت مود", "light mode");
        put(m, "فول اسکرین", "full screen");
        put(m, "اسکرین شات", "screenshot");
        put(m, "اسکرین رکوردینگ", "screen recording");
        put(m, "ریسپانسیو", "responsive");
        put(m, "رسپانسیو", "responsive");
        put(m, "لی اوت", "layout");
        put(m, "پدینگ", "padding");
        put(m, "مارجین", "margin");
        put(m, "بوردر ردیوس", "border radius");
        put(m, "بردر ریدیوس", "border radius");
        put(m, "گرادیانت", "gradient");
        put(m, "گرادینت", "gradient");
        put(m, "اوپاسیتی", "opacity");
        put(m, "اپسیتی", "opacity");
        put(m, "اسموت", "smooth");
        put(m, "اسموث", "smooth");
        put(m, "فید این", "fade in");
        put(m, "فید اوت", "fade out");
        put(m, "فریم ریت", "frame rate");
        put(m, "اف پی اس", "FPS");
        put(m, "پی ان جی", "PNG");
        put(m, "جی پگ", "JPEG");
        put(m, "جی ای اف", "GIF");
        put(m, "ام پی فور", "MP4");
        put(m, "ام پی ۴", "MP4");
        put(m, "ام پی تری", "MP3");
        put(m, "ام پی ۳", "MP3");
        put(m, "پی اس دی", "PSD");
        put(m, "ار جی بی", "RGB");
        put(m, "سی ام وای کی", "CMYK");
        put(m, "دی پی ای", "DPI");
        put(m, "ادوبی ایکس دی", "Adobe XD");
        put(m, "ادوبی فتوشاپ", "Adobe Photoshop");
        put(m, "ادوبی فوتوشاپ", "Adobe Photoshop");
        put(m, "پریمیر پرو", "Premiere Pro");
        put(m, "داوینچی ریزالو", "DaVinci Resolve");
        put(m, "داوینچی ریزولو", "DaVinci Resolve");
        put(m, "کنوا", "Canva");
        put(m, "کانوا", "Canva");
        put(m, "سینما فور دی", "Cinema 4D");
        put(m, "سینما ۴ دی", "Cinema 4D");
        put(m, "انریل انجین", "Unreal Engine");
        put(m, "یونیتی", "Unity");
        put(m, "موشن گرافیک", "motion graphics");
        put(m, "موشن گرافیکس", "motion graphics");
        put(m, "استوری برد", "storyboard");
        put(m, "دیزاین توکن", "design token");
        put(m, "گوگل پلی", "Google Play");
        put(m, "گوگل پلی استور", "Google Play Store");
        put(m, "اپ استور", "App Store");
        put(m, "پلی استور", "Play Store");
        put(m, "گوگل درایو", "Google Drive");
        put(m, "گوگل مپ", "Google Maps");
        put(m, "گوگل مپس", "Google Maps");
        put(m, "گوگل شیت", "Google Sheets");
        put(m, "گوگل شیتس", "Google Sheets");
        put(m, "گوگل داکس", "Google Docs");
        put(m, "گوگل میت", "Google Meet");
        put(m, "جی میل", "Gmail");
        put(m, "گوگل کروم", "Google Chrome");
        put(m, "فایرفاکس", "Firefox");
        put(m, "مایکروسافت اج", "Microsoft Edge");
        put(m, "مایکروسافت تیمز", "Microsoft Teams");
        put(m, "مایکروسافت افیس", "Microsoft Office");
        put(m, "مایکروسافت ورد", "Microsoft Word");
        put(m, "وان درایو", "OneDrive");
        put(m, "اوت لوک", "Outlook");
        put(m, "تلگرام", "Telegram");
        put(m, "واتس اپ", "WhatsApp");
        put(m, "واتساپ", "WhatsApp");
        put(m, "اینستاگرام", "Instagram");
        put(m, "اینستا گرام", "Instagram");
        put(m, "یوتیوب", "YouTube");
        put(m, "یو تیوب", "YouTube");
        put(m, "تیک تاک", "TikTok");
        put(m, "اسپاتیفای", "Spotify");
        put(m, "ورد پرس", "WordPress");
        put(m, "وو کامرس", "WooCommerce");
        put(m, "پروداکت منیجر", "product manager");
        put(m, "پروجکت منیجر", "project manager");
        put(m, "پروداکت اونر", "product owner");
        put(m, "پروداکت دیزاین", "product design");
        put(m, "یوزر استوری", "user story");
        put(m, "یوزر جرنی", "user journey");
        put(m, "یوز کیس", "use case");
        put(m, "بیزینس پلن", "business plan");
        put(m, "بیزنس پلن", "business plan");
        put(m, "بیزینس مدل", "business model");
        put(m, "بیزنس مدل", "business model");
        put(m, "برین استورمینگ", "brainstorming");
        put(m, "بنچ مارک", "benchmark");
        put(m, "دد لاین", "deadline");
        put(m, "فید بک", "feedback");
        put(m, "فری لنسر", "freelancer");
        put(m, "استارت اپ", "startup");
        put(m, "سافت ور از ا سرویس", "SaaS");
        put(m, "اچ ار", "HR");
        put(m, "سی ای او", "CEO");
        put(m, "سی تی او", "CTO");
        put(m, "سی اف او", "CFO");
        put(m, "سی او او", "COO");
        put(m, "ام بی ای", "MBA");
        put(m, "ان دی ای", "NDA");
        put(m, "اس ال ای", "SLA");
        put(m, "کی وای سی", "KYC");
        put(m, "اس دبلیو او تی", "SWOT");
        put(m, "پی اند ال", "P&L");
        put(m, "ای پی او", "IPO");
        put(m, "ای تی اف", "ETF");
        put(m, "جی دی پی", "GDP");
        put(m, "وی ای تی", "VAT");
        put(m, "ایبیتدا", "EBITDA");
        put(m, "کش فلو", "cash flow");
        put(m, "بالانس شیت", "balance sheet");
        put(m, "بریک ایون", "break-even");
        put(m, "استاپ لاس", "stop loss");
        put(m, "استاپ لوس", "stop loss");
        put(m, "تیک پروفیت", "take profit");
        put(m, "پرایس اکشن", "price action");
        put(m, "بک تست", "backtest");
        put(m, "ار اس ای", "RSI");
        put(m, "ام ای سی دی", "MACD");
        put(m, "یو اس دی تی", "USDT");
        put(m, "بی تی سی", "BTC");
        put(m, "ان اف تی", "NFT");
        put(m, "اسمارت کانترکت", "smart contract");
        put(m, "دیجیتال مارکتینگ", "digital marketing");
        put(m, "سوشال مدیا", "social media");
        put(m, "پرفورمنس مارکتینگ", "performance marketing");
        put(m, "اینفلوئنسر مارکتینگ", "influencer marketing");
        put(m, "کپی رایتینگ", "copywriting");
        put(m, "لید جنریشن", "lead generation");
        put(m, "کانورژن ریت", "conversion rate");
        put(m, "کانورشن ریت", "conversion rate");
        put(m, "کلیک ترو ریت", "click-through rate");
        put(m, "کال تو اکشن", "call to action");
        put(m, "سی تی ای", "CTA");
        put(m, "سی تی ار", "CTR");
        put(m, "سی پی سی", "CPC");
        put(m, "سی پی ام", "CPM");
        put(m, "سی پی ای", "CPA");
        put(m, "سی ای سی", "CAC");
        put(m, "ال تی وی", "LTV");
        put(m, "ار او ای اس", "ROAS");
        put(m, "اس ای ام", "SEM");
        put(m, "سی ام اس", "CMS");
        put(m, "اف ای کیو", "FAQ");
        put(m, "ای بی تست", "A/B test");
        put(m, "سرچ کنسول", "Search Console");
        put(m, "بک لینک", "backlink");
        put(m, "پت اسکن", "PET scan");
        put(m, "ای کی جی", "EKG");
        put(m, "ای ای جی", "EEG");
        put(m, "ای ام جی", "EMG");
        put(m, "سی بی سی", "CBC");
        put(m, "سی ار پی", "CRP");
        put(m, "ازمایش ای اس ار", "آزمایش ESR");
        put(m, "تی اس اچ", "TSH");
        put(m, "اچ بی ای وان سی", "HbA1c");
        put(m, "اچ بی ای یک سی", "HbA1c");
        put(m, "اچ دی ال", "HDL");
        put(m, "ال دی ال", "LDL");
        put(m, "بی ام ای", "BMI");
        put(m, "سی پی ار", "CPR");
        put(m, "ای وی اف", "IVF");
        put(m, "ای ان تی", "ENT");
        put(m, "ان ای سی یو", "NICU");
        put(m, "پی ای سی یو", "PICU");
        put(m, "ای دی اچ دی", "ADHD");
        put(m, "او سی دی", "OCD");
        put(m, "پی تی اس دی", "PTSD");
        put(m, "سی بی تی", "CBT");
        put(m, "اچ ای وی", "HIV");
        put(m, "اچ پی وی", "HPV");
        put(m, "پی اچ دی", "PhD");
        put(m, "دی او ای", "DOI");
        put(m, "ای اس بی ان", "ISBN");
        put(m, "ای اس اس ان", "ISSN");
        put(m, "اس پی اس اس", "SPSS");
        put(m, "پی ولیو", "p-value");
        put(m, "استاندارد دیوییشن", "standard deviation");
        put(m, "پیر ریویو", "peer review");
        put(m, "متا انالیز", "meta-analysis");
        put(m, "سیستماتیک ریویو", "systematic review");
        put(m, "گوگل اسکالر", "Google Scholar");
        put(m, "پاب مد", "PubMed");
        put(m, "لاتک", "LaTeX");
        put(m, "اند نوت", "EndNote");
        put(m, "زوترو", "Zotero");
        put(m, "اسکچ اپ", "SketchUp");
        put(m, "کتیا", "CATIA");
        put(m, "انسیس", "ANSYS");
        put(m, "سیمولینک", "Simulink");
        put(m, "بی ای ام", "BIM");
        put(m, "سی ای دی", "CAD");
        put(m, "سی ان سی", "CNC");
        put(m, "پی سی بی", "PCB");
        put(m, "اف پی جی ای", "FPGA");
        put(m, "اسکادا", "SCADA");
        put(m, "جی ای اس", "GIS");
        put(m, "جی پی اس", "GPS");
        put(m, "ار اف ای دی", "RFID");
        put(m, "ان اف سی", "NFC");
        put(m, "ال ای دی", "LED");
        put(m, "ال سی دی", "LCD");
        put(m, "او ال ای دی", "OLED");
        put(m, "اچ دی ام ای", "HDMI");
        put(m, "یو اس بی", "USB");
        put(m, "یو اس بی سی", "USB-C");
        put(m, "یو اس بی تایپ سی", "USB-C");
        put(m, "سی پی یو", "CPU");
        put(m, "جی پی یو", "GPU");
        put(m, "تی پی یو", "TPU");
        put(m, "ار ای ام", "RAM");
        put(m, "اس اس دی", "SSD");
        put(m, "اچ دی دی", "HDD");
        put(m, "ان وی ام ای", "NVMe");
        put(m, "دی دی ار فایو", "DDR5");
        put(m, "دی دی ار پنج", "DDR5");
        put(m, "اینتل", "Intel");
        put(m, "انویدیا", "NVIDIA");
        put(m, "ان ویدیا", "NVIDIA");
        put(m, "ای ام دی", "AMD");
        put(m, "جی فورس", "GeForce");
        put(m, "ار تی ایکس", "RTX");
        put(m, "بایوس", "BIOS");
        put(m, "یو ای اف ای", "UEFI");
        put(m, "او اس", "OS");
        put(m, "تری دی پرینتینگ", "3D printing");
        put(m, "ای اس او", "ISO");
        put(m, "ای تریپل ای", "IEEE");
        put(m, "گیت لب", "GitLab");
        put(m, "مک او اس", "macOS");
        put(m, "ای ای", "AI");
        put(m, "ای ای ایجنت", "AI agent");
        put(m, "ژوپیتر نوت بوک", "Jupyter Notebook");
        put(m, "جوپیتر نوت بوک", "Jupyter Notebook");
        put(m, "انتی الیازینگ", "anti-aliasing");
        put(m, "بش اسکریپت", "Bash script");
        put(m, "دیالوگ باکس", "dialog box");
        put(m, "زیپ فایل", "ZIP file");
        put(m, "اپاچی کافکا", "Apache Kafka");
        put(m, "سلنیوم وب درایور", "Selenium WebDriver");
        put(m, "ویندوز ترمینال", "Windows Terminal");
        put(m, "گیت پول", "Git pull");
        put(m, "گیت هاب دسکتاپ", "GitHub Desktop");
        put(m, "گیت هاب ریلیز", "GitHub release");
        put(m, "مایکروسافت", "Microsoft");
        put(m, "گوگل", "Google");
        put(m, "اپل واچ", "Apple Watch");
        put(m, "ایپد", "iPad");
        put(m, "مک بوک", "MacBook");
        put(m, "ایرپادز", "AirPods");
        put(m, "ایرپاد", "AirPods");
        put(m, "اندروید اس دی کی", "Android SDK");
        put(m, "اندروید امولاتور", "Android emulator");
        put(m, "کیو ار کد", "QR code");
        put(m, "لوکال هاست", "localhost");
        put(m, "فرانت اند دولوپر", "frontend developer");
        put(m, "بک اند دولوپر", "backend developer");
        put(m, "فول استک دولوپر", "full-stack developer");
        put(m, "ای پی ای داکیومنتیشن", "API documentation");
        put(m, "یو ایکس دیزاین", "UX design");
        put(m, "داکر هاب", "Docker Hub");
        put(m, "جیسون وب توکن", "JSON Web Token");
        return Collections.unmodifiableMap(m);
    }

    private static void put(Map<String, String> m, String fa, String en) {
        String key = normalizePhrase(fa);
        FORMS.add(key);
        maxBuiltin = Math.max(maxBuiltin, countSpaces(key)+1);
        if (!key.isEmpty()) m.put(key.replace(" ",""), en);
    }

    /**
     * Apply built-in + custom English term replacements to Persian text.
     *
     * @param text        input text
     * @param customRules optional newline-separated rules:
     *                    {@code فارسی=English} to add/override, or {@code -فارسی} to disable a built-in term.
     */
    static String apply(String text, String customRules) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;

        Map<String, String> dict = BUILTIN;
        Set<String> forms=FORMS;
        Set<String> excluded = Collections.emptySet();
        int maxWords = maxBuiltin;

        if (customRules != null && !customRules.trim().isEmpty()) {
            dict = new HashMap<>(BUILTIN);
            forms=new HashSet<>(FORMS);
            excluded = new HashSet<>();
            String[] lines = customRules.split("\\r?\\n");
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("-")) {
                    String k = normalizePhrase(line.substring(1));
                    if (!k.isEmpty()) excluded.add(k.replace(" ",""));
                    continue;
                }
                int sep = line.indexOf('=');
                if (sep < 0) sep = line.indexOf("->");
                if (sep <= 0) continue;
                int valStart = line.charAt(sep) == '=' ? sep + 1 : sep + 2;
                String k = normalizePhrase(line.substring(0, sep));
                String v = line.substring(valStart).trim();
                if (!k.isEmpty() && !v.isEmpty()) {
                    dict.put(k.replace(" ",""), v);
                    forms.add(k);
                    excluded.remove(k.replace(" ",""));
                    int words = countSpaces(k) + 1;
                    if (words > maxWords) maxWords = words;
                }
            }
        }

        List<String> words = new ArrayList<>();
        List<String> normWords = new ArrayList<>();
        List<String> seps = new ArrayList<>();
        tokenize(text, words, normWords, seps);
        if (words.isEmpty()) return text;

        StringBuilder out = new StringBuilder(text.length());
        out.append(seps.get(0));
        int n = words.size();
        int i = 0;
        while (i < n) {
            String matched = null;
            int matchedLen = 0;
            int maxTry = Math.min(maxWords, n - i);
            for (int len = maxTry; len >= 1; len--) {
                if (len > 1 && !onlySpacesBetween(seps, i, len)) continue;
                String phrase = joinNorm(normWords, i, len);
                if(!dict.containsKey(phrase) && !excluded.contains(phrase) && !phrase.contains("ها")) continue;
                if (len>1) {
                    StringBuilder form=new StringBuilder(normWords.get(i));
                    for(int j=i+1;j<i+len;j++) {
                        if(!seps.get(j).equals("‌") && !seps.get(j).equals("\u200d")) form.append(' ');
                        form.append(normWords.get(j));
                    }
                    String f=form.toString();
                    if(f.contains(" ") && !forms.contains(f) && !forms.contains(String.join(" ", normWords.subList(i,i+len)))) {
                        boolean known=false;
                        for(String suffix:SUFFIXES) if(f.endsWith(suffix) && forms.contains(f.substring(0,f.length()-suffix.length()).trim())) {known=true;break;}
                        if(!known) continue;
                    }
                }
                if (excluded.contains(phrase)) {
                    StringBuilder original=new StringBuilder(words.get(i));
                    for(int j=i+1;j<i+len;j++) original.append(seps.get(j)).append(words.get(j));
                    matched=original.toString(); matchedLen=len; break;
                }
                String hit = dict.get(phrase);
                if(hit==null && phrase.contains("ها")) {
                    for(String suffix:SUFFIXES) {
                        if (!phrase.endsWith(suffix)) continue;
                        String base=phrase.substring(0,phrase.length()-suffix.length());
                        if(dict.containsKey(base) && !excluded.contains(base)) {
                            hit=dict.get(base)+"‌"+suffix; break;
                        }
                    }
                }
                if(hit!=null) {matched=hit; matchedLen=len; break;}
            }
            if (matched != null) {
                out.append(matched);
                i += matchedLen;
                out.append(seps.get(i));
            } else {
                out.append(words.get(i));
                i++;
                out.append(seps.get(i));
            }
        }
        return out.toString();
    }

    private static boolean onlySpacesBetween(List<String> seps, int startWord, int len) {
        for (int k = startWord + 1; k < startWord + len; k++) {
            String s = seps.get(k);
            for (int j = 0; j < s.length(); j++) {
                char c = s.charAt(j);
                if (c != ' ' && c != '\t' && c != '\u200c' && c != '\u00a0' && c != '\u200d') return false;
            }
        }
        return true;
    }

    private static String joinNorm(List<String> normWords, int start, int len) {
        if (len == 1) return normWords.get(start);
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < len; k++) {
            sb.append(normWords.get(start + k));
        }
        return sb.toString();
    }

    private static int countSpaces(String s) {
        int c = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ' ') c++;
        return c;
    }

    private static void tokenize(String text, List<String> words,
                                 List<String> normWords, List<String> seps) {
        int i = 0, n = text.length();
        StringBuilder sep = new StringBuilder();
        while (i < n) {
            int cp = text.codePointAt(i);
            if (isWordChar(cp)) {
                seps.add(sep.toString());
                sep.setLength(0);
                int start = i;
                while (i < n) {
                    int c = text.codePointAt(i);
                    if (!isWordChar(c)) break;
                    i += Character.charCount(c);
                }
                int end = i;
                while (end > start && text.charAt(end - 1) == '\u200c') end--;
                String w = text.substring(start, end);
                words.add(w);
                normWords.add(normalizeWord(w));
                if (end < i) sep.append(text, end, i);
            } else {
                sep.appendCodePoint(cp);
                i += Character.charCount(cp);
            }
        }
        seps.add(sep.toString());
    }

    private static boolean isWordChar(int cp) {
        return Character.isLetterOrDigit(cp) || cp == 0x0640
                || Character.getType(cp) == Character.NON_SPACING_MARK;
    }

    static String normalizePhrase(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        boolean prevSpace = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK || c == 'ـ') continue;
            if (Character.isWhitespace(c) || c == '\u200c') {
                if (!prevSpace) { sb.append(' '); prevSpace = true; }
            } else {
                sb.append(foldChar(c));
                prevSpace = false;
            }
        }
        int len = sb.length();
        if (len > 0 && sb.charAt(len - 1) == ' ') sb.setLength(len - 1);
        return sb.toString();
    }

    private static String normalizeWord(String w) {
        return normalizePhrase(w);
    }

    private static char foldChar(char c) {
        if (c == 'ي' || c == 'ى') return 'ی';
        if (c == 'ك') return 'ک';
        if (c == 'أ' || c == 'إ' || c == 'ٱ' || c == 'آ') return 'ا';
        if (c == 'ة') return 'ه';
        return Character.toLowerCase(c);
    }
}
