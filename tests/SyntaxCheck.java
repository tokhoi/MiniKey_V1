import javax.tools.JavaCompiler;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import com.sun.source.util.JavacTask;
import java.util.Arrays;
import java.util.stream.Collectors;

public class SyntaxCheck {
    public static void main(String[] args) throws Exception {
        JavaCompiler compiler=ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics=new DiagnosticCollector<>();
        try(StandardJavaFileManager files=compiler.getStandardFileManager(diagnostics,null,java.nio.charset.StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units=files.getJavaFileObjectsFromStrings(Arrays.asList(args));
            JavacTask task=(JavacTask)compiler.getTask(null,files,diagnostics,Arrays.asList("-proc:none"),null,units);
            task.parse(); // Parse Java grammar without resolving Android classes (SDK not present).
        }
        String errs=diagnostics.getDiagnostics().stream().filter(d->d.getKind()==Diagnostic.Kind.ERROR)
            .map(Object::toString).collect(Collectors.joining("\n"));
        if(!errs.isEmpty()) throw new AssertionError(errs);
        System.out.println("PASS Java grammar: "+args.length+" files parsed");
    }
}
