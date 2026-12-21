package simulator.demos;

import simulator.process.UserlandProcess;

final class HelloWorld extends UserlandProcess {
    @Override
    public void main() {
        while (true) {
            System.out.println("Hello World");
            cooperate();
        }
    }
}
