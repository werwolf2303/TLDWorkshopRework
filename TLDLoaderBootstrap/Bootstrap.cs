using System;
using System.IO;
using System.Linq;
using System.Reflection;
using Mono.Cecil;
using Mono.Cecil.Cil;

namespace Doorstop
{
    public class Entrypoint
    {
        private static readonly string ManagedPath = Path.Combine(
            AppDomain.CurrentDomain.BaseDirectory,
            "TheLongDrive_Data", "Managed"
        );

        private static readonly string LogPath = Path.Combine(
            AppDomain.CurrentDomain.BaseDirectory,
            "TLDLoaderBootstrap.log"
        );

        public static void Start()
        {
            try
            {
                Log("Starting TLDLoaderBootstrap");

                Assembly.LoadFrom(Path.Combine(ManagedPath, "TLDLoader.dll"));
                Log("Loaded TLDLoader.dll");

                var tldModule = AssemblyDefinition.ReadAssembly(
                    Path.Combine(ManagedPath, "TLDLoader.dll")
                ).MainModule;

                var module = AssemblyDefinition.ReadAssembly(
                    Path.Combine(ManagedPath, "Assembly-CSharp.dll")
                ).MainModule;

                var modLoaderType = tldModule.GetType("TLDLoader.ModLoader");
                var initMainMenu = module.ImportReference(modLoaderType.Methods.First(m => m.Name == "InitMainMenu"));
                var dbInit = module.ImportReference(modLoaderType.Methods.First(m => m.Name == "dbInit"));

                InjectPrefix(module.GetType("mainmenuscript"), "Start", initMainMenu);
                Log("Patched mainmenuscript.Start");

                InjectPostfix(module.GetType("itemdatabase"), "Awake", dbInit);
                Log("Patched itemdatabase.Awake");

                var ms = new MemoryStream();
                module.Assembly.Write(ms);
                Assembly.Load(ms.ToArray());
                Log("Loaded patched Assembly-CSharp");
            }
            catch (Exception e)
            {
                Log($"Error: {e}");
            }
        }

        private static void InjectPrefix(TypeDefinition type, string methodName, MethodReference call)
        {
            var method = type.Methods.First(m => m.Name == methodName);
            var il = method.Body.GetILProcessor();
            il.InsertBefore(method.Body.Instructions[0], il.Create(OpCodes.Call, call));
        }

        private static void InjectPostfix(TypeDefinition type, string methodName, MethodReference call)
        {
            var method = type.Methods.First(m => m.Name == methodName);
            var il = method.Body.GetILProcessor();
            il.InsertBefore(method.Body.Instructions.Last(), il.Create(OpCodes.Call, call));
        }

        private static void Log(string message)
        {
            File.AppendAllText(LogPath, $"[{DateTime.Now:HH:mm:ss}] {message}\n");
        }
    }
}