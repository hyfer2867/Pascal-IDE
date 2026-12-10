#import <AppKit/AppKit.h>
#include <unistd.h>

int main(int argc, char **argv) {
    @autoreleasepool {
        NSBundle *bundle = NSBundle.mainBundle;
        NSString *root = [bundle objectForInfoDictionaryKey:@"PascalStudioWorkspace"];
        NSString *launcher = [root stringByAppendingPathComponent:@"desktop/launch-macos"];
        NSString *icon = [bundle pathForResource:@"PascalStudio" ofType:@"icns"];
        if (icon) setenv("PASCAL_STUDIO_ICON", icon.fileSystemRepresentation, 1);
        argv[0] = (char *)launcher.fileSystemRepresentation;
        execv(argv[0], argv);
        [NSApplication sharedApplication];
        NSAlert *alert = [[NSAlert alloc] init];
        alert.messageText = @"Pascal Studio could not start";
        alert.informativeText = @"The Pascal Studio project may have moved. Rebuild the app from its current location.";
        [alert runModal];
        return 1;
    }
}
