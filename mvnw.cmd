@REM Maven Wrapper script for Windows
@IF "%JAVA_HOME%" == "" (
  FOR /F "tokens=*" %%F IN ('where javac 2^>NUL') DO (
    SET "JAVA_HOME=%%~dpF"
    CALL SET "JAVA_HOME=%%JAVA_HOME:bin\=%%"
    GOTO :foundJava
  )
)
:foundJava

@SET MAVEN_PROJECTBASEDIR=%MAVEN_BASEDIR%
@IF "%MAVEN_PROJECTBASEDIR%" == "" @SET MAVEN_PROJECTBASEDIR=%~dp0

@"%JAVA_HOME%\bin\java.exe" ^
  %MAVEN_OPTS% ^
  -classpath "%MAVEN_PROJECTBASEDIR%\.mvn\wrapper\maven-wrapper.jar" ^
  "-Dmaven.multiModuleProjectDirectory=%MAVEN_PROJECTBASEDIR%" ^
  org.apache.maven.wrapper.MavenWrapperMain %*
