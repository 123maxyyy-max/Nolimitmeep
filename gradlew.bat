@rem ---------------------------------------------------------------------------
@rem NoLimitMeeps Aura - Gradle wrapper launcher (Windows)
@rem
@rem Usage:  gradlew.bat build
@rem ---------------------------------------------------------------------------
@echo off
setlocal

set APP_HOME=%~dp0

if defined JAVA_HOME (
    set "JAVACMD=%JAVA_HOME%\bin\java.exe"
) else (
    set "JAVACMD=java.exe"
)

"%JAVACMD%" -Xmx64m -Dorg.gradle.appname=gradlew -classpath "%APP_HOME%gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*

endlocal
