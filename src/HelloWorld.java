public class HelloWorld extends UserlandProcess {
    //same class just removed the timer to hog the cpu
    public void main() {    
        while (true) {
            System.out.println("Hello World");
            cooperate();
        }       
    }   
}
